package tachiyomi.data.seiten

import app.cash.sqldelight.async.coroutines.awaitAsList
import app.cash.sqldelight.async.coroutines.awaitAsOneOrNull
import dev.zacsweers.metro.Inject
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.builtins.serializer
import kotlinx.serialization.json.Json
import tachiyomi.data.Database
import tachiyomi.data.subscribeToList
import tachiyomi.data.subscribeToOneOrNull

/**
 * Seiten: acesso às tabelas próprias do app (status, nota, tags e estatísticas por dia).
 * As obras são identificadas por fonte + endereço, que não mudam de um aparelho para outro.
 */
@Inject
class SeitenRepository(
    private val database: Database,
) {

    data class Obra(
        val source: Long,
        val url: String,
        val status: String? = null,
        val nota: Int? = null,
        val tags: List<String> = emptyList(),
        val concluidaEm: String? = null,
        val anotacao: String? = null,
    )

    data class Dia(val dia: String, val segundos: Long, val capitulos: Long)

    /** O que a pessoa marcou numa obra: status (lendo, pausado, concluido, quero), nota de 0 a 10 e tags. */
    data class Meta(
        val status: String? = null,
        val nota: Int? = null,
        val tags: List<String> = emptyList(),
        val concluidaEm: String? = null,
    ) {
        val vazia: Boolean get() = status == null && nota == null && tags.isEmpty()
    }

    data class Evento(val dia: String, val generos: List<String>, val source: Long?, val url: String?)

    suspend fun obras(): List<Obra> {
        return database.seitenQueries
            .obras { _, status, nota, tags, concluidaEm, sourceId, url ->
                Obra(sourceId, url, status, nota?.toInt(), lerLista(tags), concluidaEm)
            }
            .awaitAsList()
    }

    suspend fun dias(): List<Dia> {
        return database.seitenQueries.dias { dia, segundos, capitulos -> Dia(dia, segundos, capitulos) }.awaitAsList()
    }

    suspend fun eventos(): List<Evento> {
        return database.seitenQueries
            .eventos { dia, generos, sourceId, url -> Evento(dia, lerLista(generos), sourceId, url) }
            .awaitAsList()
    }

    /**
     * Grava o que veio num backup. Precisa rodar depois das obras, para achar cada uma pela fonte e endereço.
     *
     * @return quantas obras foram encontradas.
     */
    suspend fun restaurar(obras: List<Obra>, dias: List<Dia>, eventos: List<Evento>): Int {
        var aplicadas = 0
        database.transaction {
            for (obra in obras) {
                val id = idDaObra(obra.source, obra.url) ?: continue
                val temDados = obra.status != null || obra.nota != null || obra.tags.isNotEmpty() ||
                    obra.concluidaEm != null
                if (temDados) {
                    database.seitenQueries.salvarObra(
                        mangaId = id,
                        status = obra.status,
                        nota = obra.nota?.toLong(),
                        tags = escreverLista(obra.tags),
                        concluidaEm = obra.concluidaEm,
                    )
                }
                val anotacao = obra.anotacao
                if (!anotacao.isNullOrBlank()) {
                    database.seitenQueries.anotarSeVazio(notas = anotacao, mangaId = id)
                }
                aplicadas++
            }
            for (d in dias) {
                database.seitenQueries.juntarDia(dia = d.dia, segundos = d.segundos, capitulos = d.capitulos)
            }
            // Os eventos não têm como ser comparados um a um, então o backup substitui a lista inteira.
            if (eventos.isNotEmpty()) {
                database.seitenQueries.apagarEventos()
                for (evento in eventos) {
                    val source = evento.source
                    val url = evento.url
                    val id = if (source != null && url != null) idDaObra(source, url) else null
                    database.seitenQueries.inserirEvento(
                        mangaId = id,
                        dia = evento.dia,
                        generos = escreverLista(evento.generos),
                    )
                }
            }
        }
        return aplicadas
    }

    fun observarMeta(mangaId: Long): Flow<Meta> {
        return database.seitenQueries
            .obra(mangaId) { _, status, nota, tags, concluidaEm -> Meta(status, nota?.toInt(), lerLista(tags), concluidaEm) }
            .subscribeToOneOrNull()
            .map { it ?: Meta() }
    }

    /** Status definido à mão em cada obra (id da obra → lendo, pausado, concluido, quero). */
    fun observarStatus(): Flow<Map<Long, String>> {
        return database.seitenQueries
            .statusTodas { mangaId, status -> mangaId to status }
            .subscribeToList()
            .map { lista -> lista.mapNotNull { (id, status) -> status?.let { id to it } }.toMap() }
    }

    suspend fun salvarMeta(mangaId: Long, meta: Meta) {
        if (meta.vazia) {
            database.seitenQueries.apagarObra(mangaId)
        } else {
            database.seitenQueries.salvarObra(
                mangaId = mangaId,
                status = meta.status,
                nota = meta.nota?.toLong(),
                tags = escreverLista(meta.tags),
                concluidaEm = meta.concluidaEm,
            )
        }
    }

    /** Todas as tags já usadas, da mais usada para a menos usada. */
    suspend fun todasTags(): List<String> {
        return database.seitenQueries.todasTags().awaitAsList()
            .flatMap(::lerLista)
            .groupingBy { it }
            .eachCount()
            .entries
            .sortedByDescending { it.value }
            .map { it.key }
    }

    suspend fun contarStatus(): Map<String, Long> {
        return database.seitenQueries.contarStatus { status, total -> status to total }
            .awaitAsList()
            .mapNotNull { (status, total) -> status?.let { it to total } }
            .toMap()
    }

    /** Soma tempo de leitura (em segundos) e capítulos terminados ao dia informado (2026-12-13). */
    suspend fun somarLeitura(dia: String, segundos: Long, capitulos: Long) {
        if (segundos <= 0 && capitulos <= 0) return
        database.seitenQueries.somarDia(dia = dia, segundos = segundos, capitulos = capitulos)
    }

    /** Guarda um capítulo terminado com os gêneros da obra, para as estatísticas do ano. */
    suspend fun registrarCapitulo(mangaId: Long, dia: String, generos: List<String>) {
        database.transaction {
            database.seitenQueries.somarDia(dia = dia, segundos = 0, capitulos = 1)
            database.seitenQueries.inserirEvento(mangaId = mangaId, dia = dia, generos = escreverLista(generos))
        }
    }

    suspend fun generosDesde(dia: String): List<List<String>> {
        return database.seitenQueries.eventosDesde(dia) { _, generos -> lerLista(generos) }.awaitAsList()
    }

    private suspend fun idDaObra(source: Long, url: String): Long? {
        return database.seitenQueries.idDaObra(sourceId = source, url = url).awaitAsOneOrNull()
    }

    private companion object {
        val lista = ListSerializer(String.serializer())

        fun lerLista(texto: String): List<String> {
            return runCatching { Json.decodeFromString(lista, texto) }.getOrDefault(emptyList())
        }

        fun escreverLista(itens: List<String>): String = Json.encodeToString(lista, itens)
    }
}
