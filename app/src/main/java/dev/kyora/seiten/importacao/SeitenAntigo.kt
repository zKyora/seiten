package dev.kyora.seiten.importacao

import eu.kanade.tachiyomi.data.backup.models.BackupSeitenDia
import eu.kanade.tachiyomi.data.backup.models.BackupSeitenEvento
import eu.kanade.tachiyomi.data.backup.models.BackupSeitenObra
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.longOrNull

/**
 * Lê os dados do Seiten antigo (o app que usava o Suwayomi) e converte para o formato do backup do Seiten novo.
 *
 * O app antigo guardava tudo num JSON dividido em metas globais do Suwayomi:
 *   noturno.backup            → { versao, em, partes }
 *   noturno.backup.<em>.<n>   → pedaço n do JSON
 * e identificava cada obra pelo número interno do Suwayomi, que aqui vira fonte + endereço.
 */
object SeitenAntigo {

    const val PREFIXO = "noturno.backup"

    data class Obra(val source: Long, val url: String)

    data class Convertido(
        val obras: List<BackupSeitenObra>,
        val dias: List<BackupSeitenDia>,
        val eventos: List<BackupSeitenEvento>,
    )

    private val json = Json { ignoreUnknownKeys = true }

    /** Junta os pedaços das metas. Devolve null se não houver backup ou se faltar algum pedaço. */
    fun juntarPartes(metas: Map<String, String>): JsonObject? {
        val indice = metas[PREFIXO]?.let { runCatching { json.parseToJsonElement(it).jsonObject }.getOrNull() }
            ?: return null
        val em = indice["em"]?.jsonPrimitive?.longOrNull ?: return null
        val partes = indice["partes"]?.jsonPrimitive?.intOrNull ?: return null
        val texto = buildString {
            for (n in 0 until partes) {
                append(metas["$PREFIXO.$em.$n"] ?: return null)
            }
        }
        return runCatching { json.parseToJsonElement(texto).jsonObject }.getOrNull()
    }

    /** Os números de obra do Suwayomi que aparecem nos dados (para perguntar ao servidor a fonte e o endereço). */
    fun idsUsados(dados: JsonObject): Set<Int> {
        val daObras = dados["obras"]?.objeto()?.keys.orEmpty().mapNotNull { it.toIntOrNull() }
        val dosEventos = dados["eventos"]?.lista().orEmpty().mapNotNull {
            it.objeto()?.get("mangaId")?.primitivo()?.intOrNull
        }
        return (daObras + dosEventos).toSet()
    }

    fun converter(dados: JsonObject, obras: Map<Int, Obra>): Convertido {
        val convertidas = dados["obras"]?.objeto().orEmpty().mapNotNull { (id, valor) ->
            val obra = id.toIntOrNull()?.let(obras::get) ?: return@mapNotNull null
            val meta = valor.objeto() ?: return@mapNotNull null
            BackupSeitenObra(
                source = obra.source,
                url = obra.url,
                status = meta["status"]?.texto(),
                nota = meta["nota"]?.primitivo()?.doubleOrNull?.let { Math.round(it).toInt().coerceIn(0, 10) },
                tags = meta["tags"]?.lista().orEmpty().mapNotNull { it.texto()?.trim()?.takeIf(String::isNotEmpty) },
                concluidaEm = meta["concluidaEm"]?.texto(),
                anotacao = meta["anotacao"]?.texto()?.takeIf { it.isNotBlank() },
            )
        }
            .filter { it.status != null || it.nota != null || it.tags.isNotEmpty() || it.anotacao != null }

        val dias = dados["dias"]?.objeto().orEmpty().mapNotNull { (dia, valor) ->
            val d = valor.objeto() ?: return@mapNotNull null
            BackupSeitenDia(
                dia = dia,
                segundos = d["segundos"]?.primitivo()?.doubleOrNull?.toLong() ?: 0,
                capitulos = d["capitulos"]?.primitivo()?.doubleOrNull?.toLong() ?: 0,
            )
        }
            .filter { it.segundos > 0 || it.capitulos > 0 }
            .sortedBy { it.dia }

        val eventos = dados["eventos"]?.lista().orEmpty().mapNotNull { valor ->
            val e = valor.objeto() ?: return@mapNotNull null
            val dia = e["dia"]?.texto() ?: return@mapNotNull null
            val obra = e["mangaId"]?.primitivo()?.intOrNull?.let(obras::get)
            BackupSeitenEvento(
                dia = dia,
                generos = e["generos"]?.lista().orEmpty().mapNotNull { it.texto() },
                source = obra?.source,
                url = obra?.url,
            )
        }

        return Convertido(convertidas, dias, eventos)
    }

    private fun JsonElement.objeto(): JsonObject? = this as? JsonObject
    private fun JsonElement.lista(): JsonArray? = this as? JsonArray
    private fun JsonElement.primitivo(): JsonPrimitive? = this as? JsonPrimitive
    private fun JsonElement.texto(): String? =
        primitivo()?.takeIf { it.isString }?.contentOrNull
}
