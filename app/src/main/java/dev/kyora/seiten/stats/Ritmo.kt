package dev.kyora.seiten.stats

import tachiyomi.data.seiten.SeitenRepository
import java.time.LocalDate

/** Dia de hoje no fuso do celular, no formato das tabelas (2026-12-13). */
fun diaDeHoje(): String = LocalDate.now().toString()

/** Resumo do ritmo de leitura para a tela de estatísticas. */
data class Ritmo(
    val hojeSegundos: Long,
    val semanaSegundos: Long,
    val mesSegundos: Long,
    val capitulosHoje: Long,
    val capitulosAno: Long,
    val sequencia: Int,
    val recorde: Int,
    val generosAno: List<Pair<String, Int>>,
)

/**
 * Calcula o ritmo a partir dos dias de leitura e dos gêneros dos capítulos terminados no ano.
 * A sequência conta dias seguidos com leitura até hoje; se hoje ainda não teve leitura, conta até ontem.
 */
fun calcularRitmo(
    dias: List<SeitenRepository.Dia>,
    generosDoAno: List<List<String>>,
    hoje: LocalDate,
): Ritmo {
    val porDia = dias
        .mapNotNull { d -> runCatching { LocalDate.parse(d.dia) }.getOrNull()?.let { it to d } }
        .toMap()
    val leu = porDia.filterValues { it.segundos > 0 || it.capitulos > 0 }.keys

    var sequencia = 0
    var dia = if (hoje in leu) hoje else hoje.minusDays(1)
    while (dia in leu) {
        sequencia++
        dia = dia.minusDays(1)
    }

    var recorde = 0
    var atual = 0
    var anterior: LocalDate? = null
    for (d in leu.sorted()) {
        atual = if (anterior != null && anterior.plusDays(1) == d) atual + 1 else 1
        recorde = maxOf(recorde, atual)
        anterior = d
    }

    val inicioSemana = hoje.minusDays(6)
    fun soma(filtro: (LocalDate) -> Boolean) = porDia.filterKeys(filtro).values.sumOf { it.segundos }

    val generos = generosDoAno
        .flatMap { lista -> lista.map { it.trim() }.filter { it.isNotEmpty() }.distinct() }
        .groupingBy { it }
        .eachCount()
        .entries
        .sortedByDescending { it.value }
        .take(6)
        .map { it.key to it.value }

    return Ritmo(
        hojeSegundos = porDia[hoje]?.segundos ?: 0,
        semanaSegundos = soma { !it.isBefore(inicioSemana) && !it.isAfter(hoje) },
        mesSegundos = soma { it.year == hoje.year && it.month == hoje.month },
        capitulosHoje = porDia[hoje]?.capitulos ?: 0,
        capitulosAno = porDia.filterKeys { it.year == hoje.year }.values.sumOf { it.capitulos },
        sequencia = sequencia,
        recorde = maxOf(recorde, sequencia),
        generosAno = generos,
    )
}

/** 3725 segundos → "1 h 2 min"; menos de um minuto → "0 min". */
fun formatarTempo(segundos: Long): String {
    val minutos = segundos / 60
    val horas = minutos / 60
    return if (horas > 0) "$horas h ${minutos % 60} min" else "$minutos min"
}

/** Status de leitura guardados pelo app, com o nome que aparece na tela. */
enum class StatusLeitura(val chave: String, val nome: String) {
    LENDO("lendo", "Lendo"),
    PAUSADO("pausado", "Pausado"),
    CONCLUIDO("concluido", "Concluído"),
    QUERO("quero", "Quero ler"),
    ;

    companion object {
        fun de(chave: String?): StatusLeitura? = entries.firstOrNull { it.chave == chave }
    }
}

/**
 * Status da obra na biblioteca: o que foi marcado à mão ou, se nada foi marcado, o automático do app antigo
 * (nada lido → quero ler; tudo lido e obra encerrada → concluído; senão → lendo).
 */
fun statusDaObra(definido: String?, lidos: Long, naoLidos: Long, statusDaFonte: Long): StatusLeitura {
    StatusLeitura.de(definido)?.let { return it }
    return when {
        lidos == 0L -> StatusLeitura.QUERO
        naoLidos == 0L && statusDaFonte in FONTE_ENCERRADA -> StatusLeitura.CONCLUIDO
        else -> StatusLeitura.LENDO
    }
}

// SManga: COMPLETED = 2, PUBLISHING_FINISHED = 4, CANCELLED = 5
private val FONTE_ENCERRADA = setOf(2L, 4L, 5L)
