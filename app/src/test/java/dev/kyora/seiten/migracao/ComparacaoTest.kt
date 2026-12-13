package dev.kyora.seiten.migracao

import io.kotest.matchers.shouldBe
import org.junit.jupiter.api.Test

class ComparacaoTest {

    @Test
    fun `resumo com buracos e capitulo extra`() {
        val r = resumir(listOf(1.0 to 10L, 2.0 to 20L, 4.0 to 40L, 4.5 to 45L, 7.0 to 70L, -1.0 to 5L))
        r.ultimo shouldBe 7.0
        r.ultimaData shouldBe 70L
        r.numeros shouldBe 5
        r.faltando shouldBe listOf(3, 5, 6)
    }

    @Test
    fun `faixas agrupadas`() {
        faixas(listOf(3, 7, 8, 9, 12)) shouldBe "3, 7–9, 12"
        faixas(emptyList()) shouldBe ""
    }

    @Test
    fun `numero do capitulo`() {
        numero(12.0) shouldBe "12"
        numero(12.5) shouldBe "12.5"
        numero(-1.0) shouldBe "—"
    }
}
