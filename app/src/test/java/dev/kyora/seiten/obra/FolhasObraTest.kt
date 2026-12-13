package dev.kyora.seiten.obra

import io.kotest.matchers.shouldBe
import org.junit.jupiter.api.Test

class FolhasObraTest {

    @Test
    fun `conta capitulos por versao`() {
        val r = contarVersoes(listOf("Official", "Official", "Unofficial", null, " "), setOf("Official", "Unofficial"))
        r shouldBe listOf("Official" to 2, "Unofficial" to 1)
    }

    @Test
    fun `esconde e mostra versao`() {
        val todas = setOf("Official", "Unofficial")
        trocarVersao(emptySet(), todas, "Unofficial", false) shouldBe setOf("Unofficial")
        trocarVersao(setOf("Unofficial"), todas, "Unofficial", true) shouldBe emptySet()
    }

    @Test
    fun `nunca esconde todas as versoes`() {
        trocarVersao(setOf("Unofficial"), setOf("Official", "Unofficial"), "Official", false) shouldBe setOf("Unofficial")
    }
}
