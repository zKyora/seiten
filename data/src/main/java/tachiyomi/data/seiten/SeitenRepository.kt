package tachiyomi.data.seiten

import app.cash.sqldelight.async.coroutines.awaitAsList
import app.cash.sqldelight.async.coroutines.awaitAsOneOrNull
import dev.zacsweers.metro.Inject
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.builtins.serializer
import kotlinx.serialization.json.Json
import tachiyomi.data.Database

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
