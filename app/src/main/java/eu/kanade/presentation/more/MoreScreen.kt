package eu.kanade.presentation.more

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import eu.kanade.tachiyomi.ui.more.DownloadQueueState
import mihon.icons.materialsymbols.MaterialSymbols
import mihon.icons.materialsymbols.automirroredrounded.ChromeReaderMode
import mihon.icons.materialsymbols.rounded.Download
import mihon.icons.materialsymbols.rounded.Info
import mihon.icons.materialsymbols.rounded.QueryStats
import mihon.icons.materialsymbols.rounded.Save
import mihon.icons.materialsymbols.rounded.Security
import mihon.icons.materialsymbols.rounded.Settings
import mihon.icons.materialsymbols.rounded.Storage
import mihon.icons.materialsymbols.rounded.Sync
import tachiyomi.presentation.core.components.ScrollbarLazyColumn
import tachiyomi.presentation.core.components.material.Scaffold

/**
 * Torii: tela "Mais" no formato do Seiten antigo — cartões com os atalhos que importam,
 * privacidade, backup e, no fim, as configurações completas.
 */
@Composable
fun MoreScreen(
    downloadQueueStateProvider: () -> DownloadQueueState,
    downloadedOnly: Boolean,
    onDownloadedOnlyChange: (Boolean) -> Unit,
    incognitoMode: Boolean,
    onIncognitoModeChange: (Boolean) -> Unit,
    onClickDownloadQueue: () -> Unit,
    onClickCategories: () -> Unit,
    onClickStats: () -> Unit,
    onClickDataAndStorage: () -> Unit,
    onClickSettings: () -> Unit,
    onClickSupport: () -> Unit,
    onClickAbout: () -> Unit,
    onClickTracking: () -> Unit = {},
    onClickReader: () -> Unit = {},
    onClickSecurity: () -> Unit = {},
    onClickDrive: () -> Unit = {},
) {
    Scaffold { contentPadding ->
        ScrollbarLazyColumn(contentPadding = contentPadding) {
            item {
                Text(
                    "Mais",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.ExtraBold,
                    fontSize = 28.sp,
                    modifier = Modifier.padding(start = 20.dp, end = 20.dp, top = 20.dp, bottom = 12.dp),
                )
            }
            item {
                val fila = downloadQueueStateProvider()
                val pendentes = when (fila) {
                    DownloadQueueState.Stopped -> 0
                    is DownloadQueueState.Paused -> fila.pending
                    is DownloadQueueState.Downloading -> fila.pending
                }
                Cartao {
                    Linha(MaterialSymbols.Rounded.QueryStats, "Estatísticas", onClick = onClickStats)
                    Linha(
                        MaterialSymbols.Rounded.Download,
                        "Downloads",
                        valor = when {
                            fila is DownloadQueueState.Paused && pendentes > 0 -> "$pendentes pausados"
                            pendentes > 0 -> "$pendentes na fila"
                            else -> null
                        },
                        onClick = onClickDownloadQueue,
                    )
                    Linha(
                        MaterialSymbols.Rounded.Sync,
                        "Rastreamento",
                        detalhe = "AniList, MyAnimeList",
                        onClick = onClickTracking,
                    )
                    Linha(
                        MaterialSymbols.AutoMirroredRounded.ChromeReaderMode,
                        "Leitura",
                        detalhe = "Modo de leitura, zoom, fundo, toques",
                        onClick = onClickReader,
                    )
                }
            }
            item {
                Cartao(titulo = "Privacidade") {
                    LinhaChave(
                        "Modo anônimo",
                        "O que ler não entra no histórico nem nas estatísticas",
                        incognitoMode,
                        onIncognitoModeChange,
                    )
                    LinhaChave(
                        "Só o que está baixado",
                        "Mostra na biblioteca apenas obras com capítulos baixados",
                        downloadedOnly,
                        onDownloadedOnlyChange,
                    )
                    Linha(
                        MaterialSymbols.Rounded.Security,
                        "Bloqueio do app",
                        detalhe = "Digital ou rosto ao abrir, tela segura",
                        onClick = onClickSecurity,
                    )
                }
            }
            item {
                Cartao(titulo = "Backup") {
                    Linha(
                        MaterialSymbols.Rounded.Save,
                        "Backup no Google Drive",
                        detalhe = "Enviar agora ou restaurar",
                        onClick = onClickDrive,
                    )
                    Linha(
                        MaterialSymbols.Rounded.Storage,
                        "Dados e armazenamento",
                        detalhe = "Backup automático, pasta, importar do Seiten",
                        onClick = onClickDataAndStorage,
                    )
                }
            }
            item {
                Cartao {
                    Linha(MaterialSymbols.Rounded.Settings, "Todas as configurações", onClick = onClickSettings)
                    Linha(MaterialSymbols.Rounded.Info, "Sobre", onClick = onClickAbout)
                }
            }
            item { Spacer(Modifier.padding(bottom = 16.dp)) }
        }
    }
}

@Composable
private fun Cartao(titulo: String? = null, conteudo: @Composable ColumnScope.() -> Unit) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 6.dp)
            .clip(RoundedCornerShape(20.dp))
            .background(MaterialTheme.colorScheme.surfaceContainer)
            .padding(vertical = 6.dp),
    ) {
        if (titulo != null) {
            Text(
                titulo.uppercase(),
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.Bold,
                letterSpacing = 1.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(start = 16.dp, top = 10.dp, bottom = 4.dp),
            )
        }
        conteudo()
    }
}

@Composable
private fun Linha(
    icone: ImageVector,
    texto: String,
    detalhe: String? = null,
    valor: String? = null,
    onClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(icone, contentDescription = null, modifier = Modifier.size(20.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
        Spacer(Modifier.width(14.dp))
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(texto, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.SemiBold)
            if (detalhe != null) {
                Text(detalhe, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        if (valor != null) {
            Text(valor, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.primary)
        }
    }
}

@Composable
private fun LinhaChave(texto: String, detalhe: String, ligado: Boolean, aoMudar: (Boolean) -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { aoMudar(!ligado) }
            .padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(texto, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.SemiBold)
            Text(detalhe, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Switch(checked = ligado, onCheckedChange = aoMudar)
    }
}
