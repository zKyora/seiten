package dev.kyora.seiten.stats

import io.kotest.matchers.shouldBe
import org.junit.jupiter.api.Test
import tachiyomi.data.seiten.SeitenRepository.Dia
import java.time.LocalDate

class RitmoTest {

    private val hoje = LocalDate.parse("2026-12-13")

    @Test
    fun `sequencia conta ate ontem quando hoje ainda nao teve leitura`() {
        val dias = listOf(
            Dia("2026-12-12", 600, 2),
            Dia("2026-12-11", 300, 1),
            Dia("2026-12-10", 0, 0),
            Dia("2026-12-01", 100, 1),
            Dia("2026-12-02", 100, 1),
            Dia("2026-12-03", 100, 1),
            Dia("2026-12-04", 100, 1),
        )
        val r = calcularRitmo(dias, emptyList(), hoje)
        r.sequencia shouldBe 2
        r.recorde shouldBe 4
        r.hojeSegundos shouldBe 0
    }

    @Test
    fun `somas de hoje, semana, mes e ano`() {
        val dias = listOf(
            Dia("2026-12-13", 1200, 3),
            Dia("2026-12-07", 600, 1),
            Dia("2026-12-06", 100, 1),
            Dia("2026-11-30", 50, 1),
            Dia("2025-12-13", 999, 9),
        )
        val r = calcularRitmo(dias, emptyList(), hoje)
        r.hojeSegundos shouldBe 1200
        r.semanaSegundos shouldBe 1800
        r.mesSegundos shouldBe 1900
        r.capitulosHoje shouldBe 3
        r.capitulosAno shouldBe 6
        r.sequencia shouldBe 1
    }

    @Test
    fun `generos mais lidos sem repetir dentro do mesmo capitulo`() {
        val g = listOf(listOf("Ação", "Fantasia", "Ação"), listOf("Ação"), listOf("Drama", " "))
        calcularRitmo(emptyList(), g, hoje).generosAno shouldBe listOf("Ação" to 2, "Fantasia" to 1, "Drama" to 1)
    }

    @Test
    fun `tempo formatado`() {
        formatarTempo(3725) shouldBe "1 h 2 min"
        formatarTempo(59) shouldBe "0 min"
        formatarTempo(600) shouldBe "10 min"
    }

    @Test
    fun `status automatico quando nada foi marcado`() {
        statusDaObra(null, lidos = 0, naoLidos = 10, statusDaFonte = 1) shouldBe StatusLeitura.QUERO
        statusDaObra(null, lidos = 10, naoLidos = 0, statusDaFonte = 2) shouldBe StatusLeitura.CONCLUIDO
        statusDaObra(null, lidos = 10, naoLidos = 0, statusDaFonte = 1) shouldBe StatusLeitura.LENDO
        statusDaObra("pausado", lidos = 0, naoLidos = 10, statusDaFonte = 1) shouldBe StatusLeitura.PAUSADO
    }
}
