package eu.kanade.tachiyomi.data.backup

import app.cash.sqldelight.async.coroutines.awaitAsList
import app.cash.sqldelight.async.coroutines.awaitAsOneOrNull
import dev.zacsweers.metro.Inject
import eu.kanade.tachiyomi.data.backup.models.BackupSeitenDia
import eu.kanade.tachiyomi.data.backup.models.BackupSeitenEvento
import eu.kanade.tachiyomi.data.backup.models.BackupSeitenObra
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.builtins.serializer
import kotlinx.serialization.json.Json
import tachiyomi.data.Database

/**
 * Seiten: põe no backup, e tira dele, os dados que o Mihon não tem (status, nota, tags, estatísticas por dia).
 */
@Inject
class SeitenBackup(
    private val database: Database,
) {

    suspend fun obras(): List<BackupSeitenObra> {
        return database.seitenQueries
            .obras { _, status, nota, tags, concluidaEm, sourceId, url ->
                BackupSeitenObra(
                    source = sourceId,
                    url = url,
                    status = status,
                    nota = nota?.toInt(),
                    tags = lerLista(tags),
                    concluidaEm = concluidaEm,
                )
            }
            .awaitAsList()
    }

    suspend fun dias(): List<BackupSeitenDia> {
        return database.seitenQueries
            .dias { dia, segundos, capitulos -> BackupSeitenDia(dia, segundos, capitulos) }
            .awaitAsList()
    }

    suspend fun eventos(): List<BackupSeitenEvento> {
        return database.seitenQueries
            .eventos { dia, generos, sourceId, url -> BackupSeitenEvento(dia, lerLista(generos), sourceId, url) }
            .awaitAsList()
    }

    /**
     * Grava o que veio no backup. Precisa rodar depois das obras, para achar cada uma pela fonte e endereço.
     *
     * @return quantas obras receberam dados do Seiten.
     */
    suspend fun restaurar(
        obras: List<BackupSeitenObra>,
        dias: List<BackupSeitenDia>,
        eventos: List<BackupSeitenEvento>,
    ): Int {
        var aplicadas = 0
        database.transaction {
            obras.forEach { obra ->
                val id = idDaObra(obra.source, obra.url) ?: return@forEach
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
                obra.anotacao?.takeIf { it.isNotBlank() }?.let {
                    database.seitenQueries.anotarSeVazio(notas = it, mangaId = id)
                }
                aplicadas++
            }
            dias.forEach {
                database.seitenQueries.juntarDia(dia = it.dia, segundos = it.segundos, capitulos = it.capitulos)
            }
            // Os eventos não têm como ser comparados um a um, então o backup substitui a lista inteira.
            if (eventos.isNotEmpty()) {
                database.seitenQueries.apagarEventos()
                eventos.forEach { evento ->
                    val id = evento.source?.let { source -> evento.url?.let { idDaObra(source, it) } }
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

    private suspend fun idDaObra(source: Long, url: String): Long? {
        return database.seitenQueries.idDaObra(sourceId = source, url = url).awaitAsOneOrNull()
    }

    companion object {
        private val lista = ListSerializer(String.serializer())

        fun lerLista(texto: String): List<String> {
            return runCatching { Json.decodeFromString(lista, texto) }.getOrDefault(emptyList())
        }

        fun escreverLista(itens: List<String>): String = Json.encodeToString(lista, itens)
    }
}
