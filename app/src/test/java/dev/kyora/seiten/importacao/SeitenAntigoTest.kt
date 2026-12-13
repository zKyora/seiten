package dev.kyora.seiten.importacao

import eu.kanade.tachiyomi.data.backup.BackupReader
import eu.kanade.tachiyomi.data.backup.models.Backup
import eu.kanade.tachiyomi.data.backup.models.BackupManga
import io.kotest.matchers.shouldBe
import kotlinx.serialization.protobuf.ProtoBuf
import okio.Buffer
import okio.buffer
import okio.gzip
import okio.source
import org.junit.jupiter.api.Test
import java.io.ByteArrayOutputStream
import java.io.File
import java.util.zip.GZIPOutputStream

class SeitenAntigoTest {

    private val dados = """
        {"obras":{
            "30":{"status":"lendo","nota":8.6,"tags":["isekai"," favorito ",""],"anotacao":"parei no arco 2","ajustes":{"filtro":"nenhum"}},
            "31":{"ajustes":{"modo":"paginas"}},
            "99":{"status":"concluido","concluidaEm":"2026-11-02"}
        },
        "dias":{"2026-12-01":{"segundos":1800,"capitulos":4},"2026-12-02":{"segundos":0,"capitulos":0}},
        "eventos":[{"chapterId":5,"mangaId":30,"dia":"2026-12-01","generos":["Ação","Fantasia"]},
                   {"chapterId":6,"mangaId":77,"dia":"2026-12-01","generos":["Drama"]}],
        "leitor":{"fundo":"preto"}}
    """.trimIndent()

    private fun metas(texto: String, tamanho: Int): Map<String, String> {
        val partes = texto.chunked(tamanho)
        return buildMap {
            put("noturno.backup", """{"versao":1,"em":123,"partes":${partes.size}}""")
            partes.forEachIndexed { n, p -> put("noturno.backup.123.$n", p) }
            put("noturno.backup.100.0", "pedaço velho que deve ser ignorado")
        }
    }

    private val obras = mapOf(
        30 to SeitenAntigo.Obra(source = 111L, url = "/obra/a"),
        31 to SeitenAntigo.Obra(source = 111L, url = "/obra/b"),
    )

    @Test
    fun `junta as partes na ordem certa`() {
        val juntado = SeitenAntigo.juntarPartes(metas(dados, 37))!!
        SeitenAntigo.idsUsados(juntado) shouldBe setOf(30, 31, 99, 77)
    }

    @Test
    fun `falta de pedaço devolve nulo`() {
        val m = metas(dados, 37).toMutableMap().apply { remove("noturno.backup.123.2") }
        SeitenAntigo.juntarPartes(m) shouldBe null
        SeitenAntigo.juntarPartes(emptyMap()) shouldBe null
    }

    @Test
    fun `converte obras, dias e eventos`() {
        val c = SeitenAntigo.converter(SeitenAntigo.juntarPartes(metas(dados, 3500))!!, obras)

        // A obra 31 só tem ajustes de leitura e a 99 não existe mais no servidor: ficam de fora.
        c.obras.size shouldBe 1
        val obra = c.obras.single()
        obra.source shouldBe 111L
        obra.url shouldBe "/obra/a"
        obra.status shouldBe "lendo"
        obra.nota shouldBe 9
        obra.tags shouldBe listOf("isekai", "favorito")
        obra.anotacao shouldBe "parei no arco 2"

        c.dias.map { it.dia to it.segundos } shouldBe listOf("2026-12-01" to 1800L)

        c.eventos.size shouldBe 2
        c.eventos[0].url shouldBe "/obra/a"
        c.eventos[0].generos shouldBe listOf("Ação", "Fantasia")
        c.eventos[1].source shouldBe null
    }

    @Test
    fun `arquivo juntado tem as obras do servidor e os dados do Seiten`() {
        val parser = ProtoBuf
        val doServidor = parser.encodeToByteArray(
            Backup.serializer(),
            Backup(backupManga = listOf(BackupManga(source = 111L, url = "/obra/a", title = "A"))),
        )
        val gz = ByteArrayOutputStream().also { s -> GZIPOutputStream(s).use { it.write(doServidor) } }.toByteArray()
        val c = SeitenAntigo.converter(SeitenAntigo.juntarPartes(metas(dados, 3500))!!, obras)
        val extra = parser.encodeToByteArray(
            Backup.serializer(),
            Backup(backupManga = emptyList(), seitenObras = c.obras, seitenDias = c.dias, seitenEventos = c.eventos),
        )

        val arquivo = File.createTempFile("seiten", ".tachibk")
        try {
            SeitenImportador.juntar(gz, extra, arquivo)
            val bytes = arquivo.source().gzip().buffer().use { it.readByteArray() }
            val reader = BackupReader(Buffer().write(bytes), parser)

            val titulos = mutableListOf<String>()
            while (reader.nextEntry()) titulos += reader.readEntry().title
            val metadados = reader.readMetadata()

            titulos shouldBe listOf("A")
            metadados.seitenObras.single().status shouldBe "lendo"
            metadados.seitenDias.size shouldBe 1
            metadados.seitenEventos.size shouldBe 2
        } finally {
            arquivo.delete()
        }
    }
}
