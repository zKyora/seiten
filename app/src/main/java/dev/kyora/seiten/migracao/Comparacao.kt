package dev.kyora.seiten.migracao

import android.text.format.DateUtils
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import eu.kanade.domain.manga.model.toSManga
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import mihon.app.di.appGraph
import tachiyomi.domain.chapter.interactor.GetChaptersByMangaId
import tachiyomi.domain.chapter.service.ChapterRecognition
import tachiyomi.domain.manga.model.Manga
import kotlin.math.floor

/** Resumo dos capítulos de uma fonte: até onde vai, último lançamento, quantos números e os que faltam. */
data class Resumo(
    val ultimo: Double,
    val ultimaData: Long,
    val numeros: Int,
    val faltando: List<Int>,
)

/** [capitulos] = número do capítulo (−1 se desconhecido) e data de lançamento em ms. */
fun resumir(capitulos: List<Pair<Double, Long>>): Resumo {
    val conhecidos = capitulos.map { it.first }.filter { it >= 0 }
    val ultimo = conhecidos.maxOrNull() ?: -1.0
    val inteiros = conhecidos.map { floor(it).toInt() }.toSet()
    val faltando = if (ultimo >= 1) {
        (1..minOf(floor(ultimo).toInt(), 5000)).filter { it !in inteiros }
    } else {
        emptyList()
    }
    return Resumo(
        ultimo = ultimo,
        ultimaData = capitulos.maxOfOrNull { it.second } ?: 0L,
        numeros = conhecidos.map { it }.toSet().size,
        faltando = faltando,
    )
}

/** [3, 7, 8, 9, 12] → "3, 7–9, 12" (no máximo 8 faixas). */
fun faixas(numeros: List<Int>): String {
    if (numeros.isEmpty()) return ""
    val grupos = mutableListOf<IntRange>()
    var inicio = numeros.first()
    var anterior = inicio
    for (n in numeros.drop(1)) {
        if (n != anterior + 1) {
            grupos += inicio..anterior
            inicio = n
        }
        anterior = n
    }
    grupos += inicio..anterior
    val texto = grupos.take(8).joinToString(", ") { if (it.first == it.last) "${it.first}" else "${it.first}–${it.last}" }
    return if (grupos.size > 8) "$texto…" else texto
}

fun numero(n: Double): String = when {
    n < 0 -> "—"
    n % 1.0 == 0.0 -> n.toLong().toString()
    else -> n.toString()
}

private sealed interface Estado {
    data object Carregando : Estado
    data class Erro(val mensagem: String) : Estado
    data class Pronto(val atual: Resumo, val nova: Resumo, val lidoAte: Double) : Estado
}

/**
 * Torii: compara a obra atual com a escolhida em outra fonte, como no Seiten antigo — até onde cada uma vai,
 * último lançamento, quantos capítulos, buracos na numeração e até onde você leu.
 */
@Composable
fun ComparacaoMigracao(atual: Manga, nova: Manga, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val estado by produceState<Estado>(Estado.Carregando, atual.id, nova.id) {
        value = withContext(Dispatchers.IO) {
            try {
                val grafo = context.appGraph
                val getCapitulos: GetChaptersByMangaId = grafo.getChaptersByMangaId
                val daAtual = getCapitulos.await(atual.id)
                val fonte = grafo.sourceManager.get(nova.source)
                    ?: return@withContext Estado.Erro("A fonte desta obra não está instalada.")
                val daNova = fonte.getMangaUpdate(
                    manga = nova.toSManga(),
                    chapters = emptyList(),
                    fetchDetails = false,
                    fetchChapters = true,
                ).chapters
                Estado.Pronto(
                    atual = resumir(daAtual.map { it.chapterNumber to (it.dateUpload?.toEpochMilliseconds() ?: 0L) }),
                    nova = resumir(
                        daNova.map {
                            ChapterRecognition.parseChapterNumber(
                                nova.title,
                                it.name,
                                it.chapter_number.toDouble(),
                            ) to it.date_upload
                        },
                    ),
                    lidoAte = daAtual.filter { it.read && it.chapterNumber >= 0 }.maxOfOrNull { it.chapterNumber } ?: -1.0,
                )
            } catch (e: Exception) {
                Estado.Erro(e.message ?: e.javaClass.simpleName)
            }
        }
    }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(MaterialTheme.colorScheme.surfaceContainerHighest)
            .padding(horizontal = 12.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        when (val e = estado) {
            Estado.Carregando -> Row(verticalAlignment = Alignment.CenterVertically) {
                CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                Text(
                    "  Conferindo os capítulos nas duas fontes…",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            is Estado.Erro -> Text(
                "Não deu para ver os capítulos desta fonte: ${e.mensagem}",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.error,
            )
            is Estado.Pronto -> {
                val a = e.atual
                val b = e.nova
                Row {
                    Text("", modifier = Modifier.weight(1.1f))
                    Rotulo("ATUAL", MaterialTheme.colorScheme.onSurfaceVariant, Modifier.weight(1f))
                    Rotulo("ESTA", MaterialTheme.colorScheme.primary, Modifier.weight(1f))
                }
                Linha("Vai até", "Cap. ${numero(a.ultimo)}", "Cap. ${numero(b.ultimo)}", b.ultimo >= a.ultimo)
                Linha(
                    "Último lançamento",
                    quando(a.ultimaData),
                    quando(b.ultimaData),
                    if (a.ultimaData > 0) b.ultimaData >= a.ultimaData - 7 * 86_400_000L else null,
                )
                Linha("Capítulos", "${a.numeros}", "${b.numeros}", b.numeros >= a.numeros)
                Linha(
                    "Buracos",
                    if (a.faltando.isEmpty()) "nenhum" else "${a.faltando.size}",
                    if (b.faltando.isEmpty()) "nenhum" else "${b.faltando.size}",
                    b.faltando.size <= a.faltando.size,
                )
                if (e.lidoAte >= 0) {
                    val cobre = b.ultimo >= e.lidoAte
                    Text(
                        if (cobre) {
                            val frente = b.ultimo - e.lidoAte
                            "Você leu até o ${numero(e.lidoAte)}: esta fonte tem " +
                                if (frente > 0) "${numero(frente)} ${if (frente == 1.0) "capítulo" else "capítulos"} à frente." else "até ele."
                        } else {
                            "Você leu até o ${numero(e.lidoAte)}, mas esta fonte só vai até o ${numero(b.ultimo)}."
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = if (cobre) MaterialTheme.colorScheme.tertiary else MaterialTheme.colorScheme.error,
                        modifier = Modifier.padding(top = 4.dp),
                    )
                }
                if (b.faltando.isNotEmpty()) {
                    Text(
                        "Faltam nesta fonte: ${faixas(b.faltando)}.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
    }
}

private fun quando(ms: Long): String =
    if (ms > 0) DateUtils.getRelativeTimeSpanString(ms).toString() else "—"

@Composable
private fun Rotulo(texto: String, cor: Color, modifier: Modifier) {
    Text(texto, style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold, color = cor, modifier = modifier)
}

@Composable
private fun Linha(rotulo: String, atual: String, nova: String, ok: Boolean?) {
    Row(modifier = Modifier.padding(vertical = 3.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(
            rotulo,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.weight(1.1f),
        )
        Text(atual, style = MaterialTheme.typography.bodySmall, fontSize = 13.sp, modifier = Modifier.weight(1f))
        Text(
            nova,
            style = MaterialTheme.typography.bodySmall,
            fontSize = 13.sp,
            fontWeight = FontWeight.Bold,
            color = when (ok) {
                null -> MaterialTheme.colorScheme.onSurface
                true -> MaterialTheme.colorScheme.tertiary
                false -> MaterialTheme.colorScheme.error
            },
            modifier = Modifier.weight(1f),
        )
    }
}
