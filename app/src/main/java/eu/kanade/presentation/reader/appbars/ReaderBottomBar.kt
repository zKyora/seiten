package eu.kanade.presentation.reader.appbars

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import eu.kanade.tachiyomi.ui.reader.setting.ReadingMode
import mihon.icons.materialsymbols.MaterialSymbols
import mihon.icons.materialsymbols.rounded.DarkMode
import mihon.icons.materialsymbols.rounded.Settings
import mihon.icons.materialsymbols.rounded.SkipNext
import mihon.icons.materialsymbols.rounded.SkipPrevious
import kotlin.math.roundToInt

/**
 * Torii: barra de baixo do leitor no formato do Seiten antigo — página atual e barra de progresso âmbar,
 * e embaixo botões com nome: capítulo anterior, modo de leitura, noturno, ajustes e próximo capítulo.
 */
@Composable
fun ReaderBottomBar(
    mostrarPaginas: Boolean,
    currentPage: Int,
    totalPages: Int,
    onPageIndexChange: (Int) -> Unit,
    onPageIndexChangeFinished: () -> Unit,
    onPreviousChapter: () -> Unit,
    enabledPrevious: Boolean,
    onNextChapter: () -> Unit,
    enabledNext: Boolean,
    readingMode: ReadingMode,
    onClickReadingMode: () -> Unit,
    noturno: Boolean,
    onClickNoturno: () -> Unit,
    onClickSettings: () -> Unit,
    modifier: Modifier = Modifier,
    direitaParaEsquerda: Boolean = false,
) {
    Column(
        modifier = modifier
            .pointerInput(Unit) {}
            .padding(start = 16.dp, end = 16.dp, top = 10.dp, bottom = 8.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        if (mostrarPaginas && totalPages > 1) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = "$currentPage / $totalPages",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.widthIn(min = 54.dp),
                )
                // Em mangá lido da direita para a esquerda, a barra também anda para a esquerda
                CompositionLocalProvider(
                    LocalLayoutDirection provides
                        if (direitaParaEsquerda) LayoutDirection.Rtl else LayoutDirection.Ltr,
                ) {
                    Slider(
                        value = currentPage.toFloat().coerceIn(1f, totalPages.toFloat()),
                        onValueChange = { onPageIndexChange(it.roundToInt() - 1) },
                        onValueChangeFinished = onPageIndexChangeFinished,
                        valueRange = 1f..totalPages.toFloat(),
                        steps = (totalPages - 2).coerceAtLeast(0),
                        colors = SliderDefaults.colors(
                            thumbColor = MaterialTheme.colorScheme.primary,
                            activeTrackColor = MaterialTheme.colorScheme.primary,
                            inactiveTrackColor = MaterialTheme.colorScheme.surfaceContainerHighest,
                            activeTickColor = MaterialTheme.colorScheme.primary.copy(alpha = 0f),
                            inactiveTickColor = MaterialTheme.colorScheme.primary.copy(alpha = 0f),
                        ),
                        modifier = Modifier
                            .weight(1f)
                            .height(28.dp),
                    )
                }
            }
        }
        Row(
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.padding(top = 2.dp),
        ) {
            BotaoLeitor(MaterialSymbols.Rounded.SkipPrevious, "Anterior", enabledPrevious, false, onPreviousChapter)
            Spacer(Modifier.weight(1f))
            BotaoLeitor(readingMode.icon, "Modo", true, false, onClickReadingMode)
            Spacer(Modifier.weight(1f))
            BotaoLeitor(MaterialSymbols.Rounded.DarkMode, "Noturno", true, noturno, onClickNoturno)
            Spacer(Modifier.weight(1f))
            BotaoLeitor(MaterialSymbols.Rounded.Settings, "Ajustes", true, false, onClickSettings)
            Spacer(Modifier.weight(1f))
            BotaoLeitor(MaterialSymbols.Rounded.SkipNext, "Próximo", enabledNext, false, onNextChapter)
        }
    }
}

@Composable
private fun BotaoLeitor(
    icone: ImageVector,
    texto: String,
    ativo: Boolean,
    destaque: Boolean,
    onClick: () -> Unit,
) {
    val cor = if (destaque) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(3.dp),
        modifier = Modifier
            .width(64.dp)
            .clip(RoundedCornerShape(12.dp))
            .clickable(enabled = ativo, onClick = onClick)
            .alpha(if (ativo) 1f else 0.35f)
            .padding(vertical = 6.dp),
    ) {
        Icon(imageVector = icone, contentDescription = null, tint = cor, modifier = Modifier.size(22.dp))
        Text(
            text = texto,
            fontSize = 11.sp,
            fontWeight = if (destaque) FontWeight.Bold else FontWeight.SemiBold,
            color = cor,
        )
    }
}
