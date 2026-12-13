package tachiyomi.data.seiten

import app.cash.sqldelight.async.coroutines.synchronous
import app.cash.sqldelight.driver.jdbc.sqlite.JdbcSqliteDriver
import io.kotest.matchers.shouldBe
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.Test
import tachiyomi.data.Database
import tachiyomi.data.DatabaseBindings
import java.util.Properties

class SeitenRepositoryTest {

    private fun novo(): Pair<JdbcSqliteDriver, SeitenRepository> {
        val driver = JdbcSqliteDriver(
            JdbcSqliteDriver.IN_MEMORY,
            Properties().apply { put("foreign_keys", "true") },
        )
        Database.Schema.synchronous().create(driver)
        listOf(1L to "/a", 2L to "/b").forEach { (id, url) ->
            driver.execute(
                null,
                """
                INSERT INTO manga(
                    id, source_id, remote_url, remote_title, remote_status, remote_update_strategy, remote_memo,
                    user_favorite_at, user_notes, user_reader_flags, user_chapter_flags, state_chapter_fetch_interval,
                    state_initialized
                ) VALUES ($id, 10, '$url', 'Obra $id', 0, 0, X'7B7D', 1, '', 0, 0, 0, 0)
                """.trimIndent(),
                0,
            )
        }
        return driver to SeitenRepository(DatabaseBindings.providesDatabase(driver))
    }

    @Test
    fun `salva, le e apaga status, nota e tags`() = runTest {
        val (_, repo) = novo()
        repo.observarMeta(1).first() shouldBe SeitenRepository.Meta()

        repo.salvarMeta(1, SeitenRepository.Meta(status = "lendo", nota = 8, tags = listOf("isekai")))
        repo.observarMeta(1).first() shouldBe SeitenRepository.Meta("lendo", 8, listOf("isekai"))
        repo.contarStatus() shouldBe mapOf("lendo" to 1L)
        repo.todasTags() shouldBe listOf("isekai")

        repo.salvarMeta(1, SeitenRepository.Meta())
        repo.observarMeta(1).first() shouldBe SeitenRepository.Meta()
    }

    @Test
    fun `soma leitura do dia e registra capitulo`() = runTest {
        val (_, repo) = novo()
        repo.somarLeitura("2026-12-13", 120, 0)
        repo.somarLeitura("2026-12-13", 60, 0)
        repo.registrarCapitulo(2, "2026-12-13", listOf("Ação"))
        repo.dias() shouldBe listOf(SeitenRepository.Dia("2026-12-13", 180, 1))
        repo.generosDesde("2026-01-01") shouldBe listOf(listOf("Ação"))
    }

    @Test
    fun `restaura pelo endereco da obra`() = runTest {
        val (_, repo) = novo()
        val achadas = repo.restaurar(
            obras = listOf(
                SeitenRepository.Obra(10, "/b", status = "pausado", nota = 6),
                SeitenRepository.Obra(10, "/nao-existe", status = "lendo"),
            ),
            dias = listOf(SeitenRepository.Dia("2026-12-01", 300, 2)),
            eventos = emptyList(),
        )
        achadas shouldBe 1
        repo.observarMeta(2).first() shouldBe SeitenRepository.Meta("pausado", 6)
        repo.obras().single().url shouldBe "/b"
    }
}
