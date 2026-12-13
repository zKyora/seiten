package dev.kyora.seiten.drive

import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import androidx.core.content.edit
import com.google.android.gms.auth.GoogleAuthUtil
import com.google.android.gms.auth.api.identity.AuthorizationRequest
import com.google.android.gms.auth.api.identity.AuthorizationResult
import com.google.android.gms.auth.api.identity.Identity
import com.google.android.gms.common.api.Scope
import com.google.android.gms.tasks.Task
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.builtins.serializer
import kotlinx.serialization.json.Json
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.MultipartBody
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.Response
import okio.buffer
import okio.sink
import java.io.File
import java.io.IOException
import java.net.URLEncoder
import java.util.concurrent.TimeUnit
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

/**
 * Seiten: guarda os backups numa pasta "Torii" do Google Drive, como o Aurum faz com os audiolivros.
 *
 * O login usa a API de autorização do Google Play Services, que reconhece o app pelo pacote e pelo SHA-1 da
 * assinatura cadastrados num cliente OAuth do tipo Android no Google Cloud. O acesso pedido é o drive.file:
 * o app só enxerga os arquivos e pastas que ele mesmo criou, nada mais do Drive.
 */
class SeitenDrive(private val context: Context) {

    @Serializable
    data class Arquivo(
        val id: String,
        val name: String = "",
        val size: String? = null,
        val createdTime: String? = null,
    )

    @Serializable
    private data class Lista(val files: List<Arquivo> = emptyList())

    /** O Google precisa que a pessoa confirme a conta: abrir este pedido e chamar [concluirLogin] com o resultado. */
    class PrecisaEntrar(val pedido: PendingIntent) : Exception("É preciso entrar com a conta Google")

    class Erro(mensagem: String, causa: Throwable? = null) : Exception(mensagem, causa)

    private val prefs = context.getSharedPreferences("seiten_drive", Context.MODE_PRIVATE)
    private val json = Json { ignoreUnknownKeys = true }
    private val client = OkHttpClient.Builder()
        .connectTimeout(20, TimeUnit.SECONDS)
        .readTimeout(2, TimeUnit.MINUTES)
        .writeTimeout(2, TimeUnit.MINUTES)
        .build()

    var ativo: Boolean
        get() = prefs.getBoolean(CHAVE_ATIVO, false)
        private set(valor) = prefs.edit { putBoolean(CHAVE_ATIVO, valor) }

    val ultimoEnvio: Long get() = prefs.getLong(CHAVE_ULTIMO_ENVIO, 0)
    val ultimoErro: String? get() = prefs.getString(CHAVE_ULTIMO_ERRO, null)

    // ------------------------------------------------------------------------------------------ login

    /** Pede o acesso. Sem [PrecisaEntrar], o acesso já estava liberado e o Drive fica ligado. */
    suspend fun conectar() {
        token()
        ativo = true
    }

    /** Termina o login depois que a pessoa escolheu a conta na tela do Google. */
    suspend fun concluirLogin(dados: Intent?) {
        val resultado = try {
            Identity.getAuthorizationClient(context).getAuthorizationResultFromIntent(dados)
        } catch (e: Exception) {
            throw Erro("O login foi cancelado ou não deu certo.", e)
        }
        if (resultado.accessToken.isNullOrEmpty()) throw Erro("O Google não liberou o acesso ao Drive.")
        ativo = true
        pasta()
    }

    fun desconectar() {
        ativo = false
        prefs.edit { remove(CHAVE_PASTA) }
    }

    private suspend fun token(): String {
        val pedido = AuthorizationRequest.builder()
            .setRequestedScopes(listOf(Scope(ESCOPO)))
            .build()
        val resultado: AuthorizationResult = try {
            Identity.getAuthorizationClient(context).authorize(pedido).esperar()
        } catch (e: Exception) {
            throw Erro("Não consegui pedir acesso ao Drive: ${e.message}", e)
        }
        if (resultado.hasResolution()) {
            throw PrecisaEntrar(resultado.pendingIntent ?: throw Erro("O Google pediu login, mas sem tela de login."))
        }
        return resultado.accessToken?.takeIf { it.isNotEmpty() } ?: throw Erro("O Google não devolveu o acesso ao Drive.")
    }

    // ------------------------------------------------------------------------------------------ Drive

    /** Envia um backup para a pasta Torii e apaga os mais antigos, deixando os [MANTER] mais novos. */
    suspend fun enviar(dados: ByteArray, nome: String) = withContext(Dispatchers.IO) {
        try {
            val pasta = pasta()
            val metadados = """{"name":${json.encodeToString(String.serializer(), nome)},"parents":["$pasta"]}"""
            val corpo = MultipartBody.Builder()
                .setType("multipart/related".toMediaType())
                .addPart(metadados.toRequestBody("application/json; charset=UTF-8".toMediaType()))
                .addPart(dados.toRequestBody("application/octet-stream".toMediaType()))
                .build()
            chamar(
                Request.Builder()
                    .url("https://www.googleapis.com/upload/drive/v3/files?uploadType=multipart&fields=id")
                    .post(corpo),
            ).close()
            listar().drop(MANTER).forEach { velho ->
                runCatching {
                    chamar(Request.Builder().url("$API/files/${velho.id}").delete()).close()
                }
            }
            prefs.edit {
                putLong(CHAVE_ULTIMO_ENVIO, System.currentTimeMillis())
                remove(CHAVE_ULTIMO_ERRO)
            }
        } catch (e: Exception) {
            prefs.edit { putString(CHAVE_ULTIMO_ERRO, e.message ?: e.javaClass.simpleName) }
            throw e
        }
    }

    /** Backups da pasta, do mais novo para o mais antigo. */
    suspend fun listar(): List<Arquivo> = withContext(Dispatchers.IO) {
        val pasta = pasta()
        val q = enc("'$pasta' in parents and trashed = false")
        chamar(
            Request.Builder().url(
                "$API/files?q=$q&orderBy=createdTime%20desc&pageSize=100&fields=files(id,name,size,createdTime)",
            ),
        ).use { json.decodeFromString(Lista.serializer(), it.body.string()).files }
    }

    /** Baixa um backup para o cache do app e devolve o arquivo. */
    suspend fun baixar(arquivo: Arquivo): File = withContext(Dispatchers.IO) {
        val destino = File(context.cacheDir, "seiten_drive_restaurar.tachibk")
        chamar(Request.Builder().url("$API/files/${arquivo.id}?alt=media")).use { resposta ->
            destino.sink().buffer().use { it.writeAll(resposta.body.source()) }
        }
        destino
    }

    /** Acha (ou cria) a pasta Torii. Com o drive.file, o app só vê a pasta que ele mesmo criou. */
    private suspend fun pasta(): String = withContext(Dispatchers.IO) {
        prefs.getString(CHAVE_PASTA, null)?.let { id ->
            renomearSeAntiga(id)
            return@withContext id
        }
        // O app se chamava Seiten: a pasta pode ainda ter o nome antigo.
        val q = enc(
            "(name = '$NOME_PASTA' or name = '$NOME_PASTA_ANTIGO') and mimeType = '$TIPO_PASTA' and trashed = false",
        )
        val existente = chamar(Request.Builder().url("$API/files?q=$q&fields=files(id,name)")).use {
            val pastas = json.decodeFromString(Lista.serializer(), it.body.string()).files
            pastas.firstOrNull { p -> p.name == NOME_PASTA } ?: pastas.firstOrNull()
        }
        existente?.let { renomearSeAntiga(it.id, it.name) }
        val id = existente?.id ?: chamar(
            Request.Builder()
                .url("$API/files?fields=id")
                .post(
                    """{"name":"$NOME_PASTA","mimeType":"$TIPO_PASTA"}"""
                        .toRequestBody("application/json; charset=UTF-8".toMediaType()),
                ),
        ).use { json.decodeFromString(Arquivo.serializer(), it.body.string()).id }
        prefs.edit { putString(CHAVE_PASTA, id) }
        id
    }

    /** Troca o nome da pasta de "Seiten" para "Torii" uma vez só. */
    private suspend fun renomearSeAntiga(id: String, nome: String? = null) {
        if (prefs.getBoolean(CHAVE_RENOMEADA, false)) return
        if (nome == null || nome != NOME_PASTA) {
            runCatching {
                chamar(
                    Request.Builder()
                        .url("$API/files/$id?fields=id")
                        .patch("""{"name":"$NOME_PASTA"}""".toRequestBody("application/json; charset=UTF-8".toMediaType())),
                ).close()
            }.onFailure { return }
        }
        prefs.edit { putBoolean(CHAVE_RENOMEADA, true) }
    }

    /** Faz a chamada com o token. Se o token venceu, pede outro uma vez. Se a pasta sumiu, procura de novo. */
    private suspend fun chamar(builder: Request.Builder): Response = withContext(Dispatchers.IO) {
        var token = token()
        repeat(2) { tentativa ->
            val resposta = try {
                client.newCall(builder.header("Authorization", "Bearer $token").build()).execute()
            } catch (e: IOException) {
                throw Erro("Sem conexão com o Google Drive.", e)
            }
            if (resposta.isSuccessful) return@withContext resposta
            val codigo = resposta.code
            val texto = runCatching { resposta.body.string() }.getOrDefault("")
            resposta.close()
            if (codigo == 401 && tentativa == 0) {
                runCatching { GoogleAuthUtil.clearToken(context, token) }
                token = token()
                return@repeat
            }
            if (codigo == 404) prefs.edit { remove(CHAVE_PASTA) }
            throw Erro("O Drive respondeu com erro $codigo. ${texto.take(200)}")
        }
        throw Erro("O Drive recusou o acesso.")
    }

    /** Nome do arquivo no Drive: Torii_2026-12-13_04-00.tachibk. */
    fun nomeNoDrive(nomeOriginal: String): String = "Torii_" + nomeOriginal.substringAfter('_')

    private fun enc(texto: String) = URLEncoder.encode(texto, "UTF-8")

    companion object {
        private const val ESCOPO = "https://www.googleapis.com/auth/drive.file"
        private const val API = "https://www.googleapis.com/drive/v3"
        private const val NOME_PASTA = "Torii"
        private const val NOME_PASTA_ANTIGO = "Seiten"
        private const val TIPO_PASTA = "application/vnd.google-apps.folder"
        const val MANTER = 10

        private const val CHAVE_ATIVO = "ativo"
        private const val CHAVE_PASTA = "pasta"
        private const val CHAVE_ULTIMO_ENVIO = "ultimo_envio"
        private const val CHAVE_ULTIMO_ERRO = "ultimo_erro"
        private const val CHAVE_RENOMEADA = "pasta_renomeada_torii"
    }
}

private suspend fun <T> Task<T>.esperar(): T = suspendCancellableCoroutine { cont ->
    addOnSuccessListener { cont.resume(it) }
    addOnFailureListener { cont.resumeWithException(it) }
    addOnCanceledListener { cont.cancel() }
}
