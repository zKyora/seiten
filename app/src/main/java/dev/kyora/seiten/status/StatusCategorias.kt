package dev.kyora.seiten.status

import android.content.Context
import androidx.core.content.edit
import dev.kyora.seiten.stats.StatusLeitura
import dev.kyora.seiten.stats.statusDaObra
import dev.zacsweers.metro.Inject
import eu.kanade.domain.manga.interactor.UpdateManga
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import tachiyomi.data.seiten.SeitenRepository
import tachiyomi.domain.category.interactor.CreateCategoryWithName
import tachiyomi.domain.category.interactor.DeleteCategory
import tachiyomi.domain.category.interactor.GetCategories
import tachiyomi.domain.category.interactor.SetMangaCategories
import tachiyomi.domain.category.model.Category
import tachiyomi.domain.manga.interactor.GetLibraryManga
import tachiyomi.domain.manga.interactor.GetManga
import java.text.Normalizer

/**
 * Torii: as seções da biblioteca são os status de leitura. Cada status é uma categoria do Mihon
 * (Lendo, Pausado, Concluído, Quero ler) e uma obra fica em exatamente uma delas.
 * Escolher um status já coloca a obra na biblioteca, na seção certa.
 */
@Inject
class StatusCategorias(
    private val context: Context,
    private val getCategories: GetCategories,
    private val createCategoryWithName: CreateCategoryWithName,
    private val deleteCategory: DeleteCategory,
    private val setMangaCategories: SetMangaCategories,
    private val updateManga: UpdateManga,
    private val getLibraryManga: GetLibraryManga,
    private val getManga: GetManga,
    private val seitenRepository: SeitenRepository,
) {

    private val mutex = Mutex()
    private val prefs get() = context.getSharedPreferences("torii", Context.MODE_PRIVATE)

    /** Status de uma categoria pelo nome (sem diferenciar acento e maiúscula). */
    fun statusDa(categoria: Category): StatusLeitura? {
        val nome = normalizar(categoria.name)
        return StatusLeitura.entries.firstOrNull { normalizar(it.nome) == nome }
    }

    /** Status da obra (null se ela não estiver em nenhuma seção de status). */
    fun observar(mangaId: Long): Flow<StatusLeitura?> {
        return getCategories.subscribe(mangaId).map { cats -> cats.firstNotNullOfOrNull(::statusDa) }
    }

    /** Garante as quatro categorias de status, na ordem, e devolve o id de cada uma. */
    suspend fun garantir(): Map<StatusLeitura, Long> = mutex.withLock {
        var atuais = getCategories.await().filterNot { it.isSystemCategory }
        StatusLeitura.entries.forEach { status ->
            if (atuais.none { statusDa(it) == status }) {
                createCategoryWithName.await(status.nome)
                atuais = getCategories.await().filterNot { it.isSystemCategory }
            }
        }
        StatusLeitura.entries.associateWith { status -> atuais.first { statusDa(it) == status }.id }
    }

    /** Coloca a obra na biblioteca (se ainda não estiver) na seção do status escolhido. */
    suspend fun definir(mangaId: Long, status: StatusLeitura) = withContext(NonCancellable) {
        // NonCancellable: sair da tela no meio não deixa a obra pela metade (na seção, mas fora da biblioteca).
        val ids = garantir()
        // Mantém as categorias que não são de status (se a pessoa criou alguma) e troca só a de status.
        val outras = getCategories.await(mangaId)
            .filter { !it.isSystemCategory && statusDa(it) == null }
            .map { it.id }
        setMangaCategories.await(mangaId, outras + ids.getValue(status))
        // Só entra na biblioteca quem ainda não está: marcar de novo trocaria a "data em que foi adicionada".
        if (getManga.await(mangaId)?.favorite != true) updateManga.awaitUpdateFavorite(mangaId, true)
        val meta = seitenRepository.observarMeta(mangaId).first()
        seitenRepository.salvarMeta(
            mangaId,
            meta.copy(
                status = status.chave,
                concluidaEm = if (status == StatusLeitura.CONCLUIDO) {
                    meta.concluidaEm ?: java.time.LocalDate.now().toString()
                } else {
                    null
                },
            ),
        )
    }

    /** Ao terminar um capítulo: obra em "Quero ler" passa para "Lendo". */
    suspend fun aoLer(mangaId: Long) {
        val atual = getCategories.await(mangaId).firstNotNullOfOrNull(::statusDa)
        if (atual == StatusLeitura.QUERO) definir(mangaId, StatusLeitura.LENDO)
    }

    /** Quantas obras da biblioteca há em cada status. */
    suspend fun contar(): Map<StatusLeitura, Int> {
        val categorias = getCategories.await().associateBy { it.id }
        return getLibraryManga.await()
            .mapNotNull { lm -> lm.categories.firstNotNullOfOrNull { id -> categorias[id]?.let(::statusDa) } }
            .groupingBy { it }
            .eachCount()
    }

    /**
     * Uma vez só: troca as categorias antigas pelas de status. Cada obra vai para o status marcado
     * no app antigo ou, sem marcação, para o automático (nada lido → Quero ler; tudo lido e encerrada →
     * Concluído; senão → Lendo). As categorias que não são de status são apagadas depois.
     */
    suspend fun migrarUmaVez() {
        if (prefs.getBoolean(CHAVE_MIGRADO, false)) return
        val ids = garantir()
        val marcados = seitenRepository.observarStatus().first()
        getLibraryManga.await().forEach { lm ->
            val status = statusDaObra(
                definido = marcados[lm.id],
                lidos = lm.readCount,
                naoLidos = lm.unreadCount,
                statusDaFonte = lm.manga.status,
            )
            setMangaCategories.await(lm.id, listOf(ids.getValue(status)))
        }
        getCategories.await()
            .filter { !it.isSystemCategory && it.id !in ids.values }
            .forEach { deleteCategory.await(it.id) }
        prefs.edit { putBoolean(CHAVE_MIGRADO, true) }
    }

    /**
     * Toda obra da biblioteca fica em alguma seção de status. As que estão sem (adicionadas pelo Explorar sem
     * escolher seção, ou vindas de um backup antigo) ganham o status marcado antes ou o automático, sem perder
     * as outras categorias. Roda ao abrir o app e depois de restaurar um backup.
     *
     * @return quantas obras foram arrumadas.
     */
    suspend fun reconciliar(): Int {
        val ids = garantir()
        val categorias = getCategories.await().associateBy { it.id }
        val semStatus = getLibraryManga.await().filter { lm ->
            lm.categories.none { id -> categorias[id]?.let(::statusDa) != null }
        }
        if (semStatus.isEmpty()) return 0
        val marcados = seitenRepository.observarStatus().first()
        semStatus.forEach { lm ->
            val status = statusDaObra(
                definido = marcados[lm.id],
                lidos = lm.readCount,
                naoLidos = lm.unreadCount,
                statusDaFonte = lm.manga.status,
            )
            val outras = lm.categories.filter { id -> categorias[id]?.isSystemCategory == false }
            setMangaCategories.await(lm.id, outras + ids.getValue(status))
        }
        return semStatus.size
    }

    private fun normalizar(texto: String): String {
        return Normalizer.normalize(texto.trim().lowercase(), Normalizer.Form.NFD).replace(Regex("\\p{M}+"), "")
    }

    companion object {
        private const val CHAVE_MIGRADO = "status_categorias_v1"
    }
}
