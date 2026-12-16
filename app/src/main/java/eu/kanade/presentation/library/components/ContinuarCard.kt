package eu.kanade.presentation.library.components

import android.text.format.DateUtils
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import eu.kanade.presentation.manga.components.MangaCover
import tachiyomi.domain.manga.model.MangaCover as MangaCoverModel

/** Chave da pílula "Todos" na biblioteca. */
const val FILTRO_TODOS = "todos"

/**
 * Torii: card do topo da biblioteca, igual ao do Seiten antigo — capa grande, "CONTINUAR LENDO",
 * capítulo X de N, barra de progresso e o botão âmbar.
 */
@Composable
fun ContinuarCard(
    titulo: String,
    capa: MangaCoverModel,
    capituloLido: Double,
    total: Int,
    lidos: Int,
    lidoEm: Long?,
    temProximo: Boolean,
    onAbrirObra: () -> Unit,
    onContinuar: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 4.dp, vertical = 4.dp)
            .clip(RoundedCornerShape(20.dp))
            .background(MaterialTheme.colorScheme.surfaceContainer)
            .padding(14.dp),
        horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        MangaCover.Book(
            data = capa,
            modifier = Modifier.width(88.dp),
            onClick = onAbrirObra,
        )
        Column(
            // Torii: sem altura fixa — com título em 2 linhas ou fonte maior do sistema o botão não é esmagado
            modifier = Modifier
                .weight(1f)
                .heightIn(min = 132.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Text(
                text = if (temProximo) "CONTINUAR LENDO" else "EM DIA",
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.Bold,
                letterSpacing = 1.sp,
                color = MaterialTheme.colorScheme.primary,
            )
            Text(
                text = titulo,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.ExtraBold,
                fontSize = 18.sp,
                lineHeight = 22.sp,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.clickable(onClick = onAbrirObra),
            )
            Text(
                text = buildString {
                    append("Cap. ").append(numeroCapitulo(capituloLido)).append(" de ").append(total)
                    lidoEm?.let {
                        append(" · ")
                        if (System.currentTimeMillis() - it < DateUtils.MINUTE_IN_MILLIS) {
                            append("agora")
                        } else {
                            append(DateUtils.getRelativeTimeSpanString(it).toString().lowercase())
                        }
                    }
                },
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
            )
            BarraProgresso(if (total > 0) lidos.toFloat() / total else 0f)
            Box(modifier = Modifier.padding(top = 4.dp), contentAlignment = Alignment.BottomStart) {
                if (temProximo) {
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(20.dp))
                            .background(MaterialTheme.colorScheme.primary)
                            .clickable(onClick = onContinuar)
                            .padding(horizontal = 18.dp, vertical = 9.dp),
                    ) {
                        Text(
                            "Continuar",
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.ExtraBold,
                            color = MaterialTheme.colorScheme.onPrimary,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun BarraProgresso(fracao: Float) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(4.dp)
            .clip(RoundedCornerShape(2.dp))
            .background(MaterialTheme.colorScheme.surfaceContainerHighest),
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth(fracao.coerceIn(0f, 1f))
                .fillMaxHeight()
                .background(MaterialTheme.colorScheme.primary),
        )
    }
}

private fun numeroCapitulo(n: Double): String {
    if (n < 0) return "?"
    return if (n % 1.0 == 0.0) n.toLong().toString() else n.toString()
}

/** Torii: pílulas de status (Todos, Lendo, Pausado, Concluído, Quero ler) com a contagem de cada uma. */
@Composable
fun StatusPills(
    opcoes: List<Pair<String, String>>,
    selecionada: String,
    onEscolher: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        opcoes.forEach { (chave, texto) ->
            val ativa = chave == selecionada
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(18.dp))
                    .background(
                        if (ativa) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceContainerHigh,
                    )
                    .clickable { onEscolher(chave) }
                    .padding(horizontal = 14.dp, vertical = 8.dp),
            ) {
                Text(
                    texto,
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = if (ativa) FontWeight.ExtraBold else FontWeight.SemiBold,
                    color = if (ativa) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface,
                )
            }
        }
    }
}
