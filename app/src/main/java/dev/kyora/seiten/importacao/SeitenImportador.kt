package dev.kyora.seiten.importacao

import android.content.Context
import android.net.Uri
import eu.kanade.tachiyomi.data.backup.models.Backup
import eu.kanade.tachiyomi.network.NetworkHelper
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray
import kotlinx.serialization.protobuf.ProtoBuf
import mihon.domain.extension.repository.ExtensionStoreRepository
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.io.File
import java.io.IOException
import java.util.concurrent.TimeUnit
import java.util.zip.GZIPInputStream
import java.util.zip.GZIPOutputStream

/**
 * Busca tudo no servidor Suwayomi do Seiten antigo e monta um arquivo de backup que o Seiten novo restaura
 * pela tela de restauração normal: biblioteca, capítulos lidos, categorias, histórico e, junto, o status, a nota,
 * as tags, as anotações e as estatísticas que o app antigo guardava no servidor.
 */
class SeitenImportador(
    private val context: Context,
    network: NetworkHelper,
    private val protoBuf: ProtoBuf,
    private val extensionStoreRepository: ExtensionStoreRepository,
) {

    data class Resultado(
        val arquivo: Uri,
        val obrasComDados: Int,
        val dias: Int,
        val repositorios: Int,
    )

    class Erro(mensagem: String, causa: Throwable? = null) : Exception(mensagem, causa)

    private val json = Json { ignoreUnknownKeys = true }

    private val client = network.client.newBuilder()
        .connectTimeout(10, TimeUnit.SECONDS)
        .readTimeout(3, TimeUnit.MINUTES)
        .build()

    suspend fun importar(endereco: String, aoAvancar: (String) -> Unit): Resultado = withContext(Dispatchers.IO) {
        val base = normalizar(endereco) ?: throw Erro("Digite o endereço do servidor, por exemplo 192.168.0.19:4567.")

        aoAvancar("Baixando a biblioteca do servidor…")
        val backupDoServidor = baixar("$base/api/v1/backup/export/file")

        aoAvancar("Lendo status, notas e estatísticas…")
        val metas = gql(
            base,
            """query { metas(filter: { key: { startsWith: "${SeitenAntigo.PREFIXO}" } }) { nodes { key value } } }""",
        )["metas"]!!.jsonObject["nodes"]!!.jsonArray.associate {
            val o = it.jsonObject
            o["key"]!!.jsonPrimitive.content to o["value"]!!.jsonPrimitive.content
        }
        val dados = SeitenAntigo.juntarPartes(metas)
        val convertido = if (dados != null) {
            val ids = SeitenAntigo.idsUsados(dados).toList()
            val obras = if (ids.isEmpty()) {
                emptyMap()
            } else {
                gql(
                    base,
                    "query(\$ids: [Int!]) { mangas(filter: { id: { in: \$ids } }) { nodes { id sourceId url } } }",
                    buildJsonObject { putJsonArray("ids") { ids.forEach { add(JsonPrimitive(it)) } } },
                )["mangas"]!!.jsonObject["nodes"]!!.jsonArray.associate {
                    val o = it.jsonObject
                    o["id"]!!.jsonPrimitive.content.toInt() to SeitenAntigo.Obra(
                        source = o["sourceId"]!!.jsonPrimitive.content.toLong(),
                        url = o["url"]!!.jsonPrimitive.content,
                    )
                }
            }
            SeitenAntigo.converter(dados, obras)
        } else {
            SeitenAntigo.Convertido(emptyList(), emptyList(), emptyList())
        }

        aoAvancar("Adicionando os repositórios de extensões…")
        val repositorios = runCatching {
            gql(base, "query { settings { extensionRepos } }")["settings"]!!.jsonObject["extensionRepos"]!!
                .jsonArray.mapNotNull { it.jsonPrimitive.contentOrNull }
        }.getOrDefault(emptyList())
        val adicionados = repositorios.count { extensionStoreRepository.insert(it).isSuccess }

        aoAvancar("Montando o arquivo de restauração…")
        val extra = protoBuf.encodeToByteArray(
            Backup.serializer(),
            Backup(
                backupManga = emptyList(),
                seitenObras = convertido.obras,
                seitenDias = convertido.dias,
                seitenEventos = convertido.eventos,
            ),
        )
        val arquivo = File(context.cacheDir, "seiten_importacao.tachibk")
        juntar(backupDoServidor, extra, arquivo)

        Resultado(
            arquivo = Uri.fromFile(arquivo),
            obrasComDados = convertido.obras.size,
            dias = convertido.dias.size,
            repositorios = adicionados,
        )
    }

    private fun baixar(url: String): ByteArray {
        return chamar(Request.Builder().url(url).build()) { it }
    }

    private fun gql(base: String, query: String, variables: JsonObject? = null): JsonObject {
        val corpo = buildJsonObject {
            put("query", query)
            if (variables != null) put("variables", variables)
        }.toString().toRequestBody("application/json".toMediaType())
        val resposta = chamar(Request.Builder().url("$base/api/graphql").post(corpo).build()) {
            json.parseToJsonElement(it.decodeToString()).jsonObject
        }
        resposta["errors"]?.let { throw Erro("O servidor recusou a consulta: $it") }
        return resposta["data"]?.jsonObject ?: throw Erro("O servidor respondeu sem dados.")
    }

    private fun <T> chamar(request: Request, ler: (ByteArray) -> T): T {
        val resposta = try {
            client.newCall(request).execute()
        } catch (e: IOException) {
            throw Erro("Não consegui falar com o servidor. O PC está ligado e o celular na mesma rede?", e)
        }
        return resposta.use {
            when {
                it.code == 401 -> throw Erro("O servidor pediu login.")
                !it.isSuccessful -> throw Erro("O servidor respondeu com erro ${it.code}.")
                else -> ler(it.body.bytes())
            }
        }
    }

    companion object {
        const val ENDERECO_PADRAO = "192.168.0.19:4567"

        fun normalizar(endereco: String): String? {
            val limpo = endereco.trim().trimEnd('/')
            if (limpo.isEmpty()) return null
            return if (limpo.startsWith("http://") || limpo.startsWith("https://")) limpo else "http://$limpo"
        }

        /**
         * Junta o backup do servidor (gzip) com os dados extras do Seiten num arquivo só. Em protobuf, campos
         * repetidos que aparecem depois simplesmente se somam, então basta escrever um depois do outro.
         */
        fun juntar(backupGzip: ByteArray, extra: ByteArray, destino: File) {
            val semCompressao = if (backupGzip.size >= 2 && backupGzip[0] == 0x1f.toByte() && backupGzip[1] == 0x8b.toByte()) {
                GZIPInputStream(backupGzip.inputStream()).use { it.readBytes() }
            } else {
                backupGzip
            }
            GZIPOutputStream(destino.outputStream()).use {
                it.write(semCompressao)
                it.write(extra)
            }
        }
    }
}
