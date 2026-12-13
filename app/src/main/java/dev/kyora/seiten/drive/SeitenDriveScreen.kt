package dev.kyora.seiten.drive

import android.app.Activity
import android.net.Uri
import android.text.format.DateUtils
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import cafe.adriel.voyager.navigator.LocalNavigator
import cafe.adriel.voyager.navigator.currentOrThrow
import eu.kanade.presentation.components.AppBar
import eu.kanade.presentation.more.settings.screen.data.RestoreBackupScreen
import eu.kanade.presentation.util.Screen
import eu.kanade.tachiyomi.data.backup.create.BackupCreateWorker
import eu.kanade.tachiyomi.data.backup.create.BackupCreator
import eu.kanade.tachiyomi.data.backup.create.BackupOptions
import eu.kanade.tachiyomi.data.backup.restore.BackupRestoreWorker
import eu.kanade.tachiyomi.util.system.toast
import eu.kanade.tachiyomi.util.system.workManager
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import mihon.app.di.appGraph
import tachiyomi.presentation.core.components.material.Scaffold
import java.io.File
import java.time.Instant

/**
 * Seiten: liga o backup no Google Drive, envia na hora e restaura a partir de um backup que está lá.
 */
class SeitenDriveScreen : Screen() {

    @Composable
    override fun Content() {
        val navigator = LocalNavigator.currentOrThrow
        val context = LocalContext.current
        val scope = rememberCoroutineScope()
        val drive = remember { SeitenDrive(context) }
        val intervalo = remember { context.appGraph.backupPreferences.backupInterval }

        // Os dados do Drive mudam em segundo plano (o envio roda no trabalho de backup); relê de tempos em tempos.
        var versao by remember { mutableIntStateOf(0) }
        LaunchedEffect(Unit) {
            while (true) {
                delay(2_000)
                versao++
            }
        }
        val ativo = remember(versao) { drive.ativo }
        val ultimoEnvio = remember(versao) { drive.ultimoEnvio }
        val ultimoErro = remember(versao) { drive.ultimoErro }

        var ocupado by remember { mutableStateOf<String?>(null) }
        var erro by remember { mutableStateOf<String?>(null) }
        var backups by remember { mutableStateOf<List<SeitenDrive.Arquivo>?>(null) }

        val login = rememberLauncherForActivityResult(ActivityResultContracts.StartIntentSenderForResult()) { r ->
            scope.launch {
                if (r.resultCode != Activity.RESULT_OK) {
                    erro = "Login cancelado."
                    return@launch
                }
                ocupado = "Preparando a pasta Seiten no Drive…"
                try {
                    drive.concluirLogin(r.data)
                    versao++
                    context.toast("Drive conectado.")
                } catch (e: Exception) {
                    erro = e.message
                } finally {
                    ocupado = null
                }
            }
        }

        fun conectar() = scope.launch {
            erro = null
            ocupado = "Conectando…"
            try {
                drive.conectar()
                versao++
            } catch (e: SeitenDrive.PrecisaEntrar) {
                login.launch(IntentSenderRequest.Builder(e.pedido).build())
            } catch (e: Exception) {
                erro = e.message
            } finally {
                ocupado = null
            }
        }

        fun enviarAgora() {
            val arquivo = File(context.cacheDir, BackupCreator.getFilename())
            arquivo.parentFile?.mkdirs()
            arquivo.createNewFile()
            BackupCreateWorker.startNow(context, Uri.fromFile(arquivo), BackupOptions())
            context.toast("Criando o backup e enviando para o Drive…")
        }

        fun verBackups() = scope.launch {
            erro = null
            ocupado = "Lendo a pasta Seiten…"
            try {
                backups = drive.listar()
            } catch (e: SeitenDrive.PrecisaEntrar) {
                login.launch(IntentSenderRequest.Builder(e.pedido).build())
            } catch (e: Exception) {
                erro = e.message
            } finally {
                ocupado = null
            }
        }

        fun restaurar(arquivo: SeitenDrive.Arquivo) = scope.launch {
            if (BackupRestoreWorker.isRunning(context.workManager)) {
                erro = "Já tem uma restauração em andamento."
                return@launch
            }
            erro = null
            ocupado = "Baixando ${arquivo.name}…"
            try {
                val local = drive.baixar(arquivo)
                navigator.push(RestoreBackupScreen(Uri.fromFile(local).toString()))
            } catch (e: Exception) {
                erro = e.message
            } finally {
                ocupado = null
            }
        }

        Scaffold(
            topBar = {
                AppBar(title = "Backup no Google Drive", navigateUp = navigator::pop, scrollBehavior = it)
            },
        ) { contentPadding ->
            Column(
                modifier = Modifier
                    .padding(contentPadding)
                    .verticalScroll(rememberScrollState())
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Text(
                    "Cada backup do app (automático ou manual) também vai para a pasta Seiten do seu Drive. " +
                        "Ficam os ${SeitenDrive.MANTER} mais recentes. O app só enxerga essa pasta, nada mais do Drive.",
                    style = MaterialTheme.typography.bodyMedium,
                )

                if (!ativo) {
                    Button(onClick = { conectar() }, enabled = ocupado == null, modifier = Modifier.fillMaxWidth()) {
                        Text("Conectar conta Google")
                    }
                } else {
                    Text(
                        if (ultimoEnvio > 0) {
                            "Ligado. Último envio " + DateUtils.getRelativeTimeSpanString(ultimoEnvio).toString().lowercase() + "."
                        } else {
                            "Ligado. Nenhum backup enviado ainda."
                        },
                        style = MaterialTheme.typography.titleSmall,
                    )
                    ultimoErro?.let {
                        Text("O último envio falhou: $it", color = MaterialTheme.colorScheme.error)
                    }
                    if (intervalo.get() == 0) {
                        Text(
                            "O backup automático está desligado, então só vão para o Drive os backups feitos à mão.",
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            style = MaterialTheme.typography.bodySmall,
                        )
                    }
                    Button(onClick = ::enviarAgora, enabled = ocupado == null, modifier = Modifier.fillMaxWidth()) {
                        Text("Enviar backup agora")
                    }
                    OutlinedButton(onClick = { verBackups() }, enabled = ocupado == null, modifier = Modifier.fillMaxWidth()) {
                        Text("Restaurar de um backup do Drive")
                    }
                    TextButton(
                        onClick = {
                            drive.desconectar()
                            backups = null
                            versao++
                        },
                        enabled = ocupado == null,
                    ) {
                        Text("Desligar o Drive")
                    }
                }

                ocupado?.let {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
                        Text(it)
                    }
                }
                erro?.let { Text(it, color = MaterialTheme.colorScheme.error) }

                backups?.let { lista ->
                    HorizontalDivider()
                    if (lista.isEmpty()) {
                        Text("Nenhum backup na pasta Seiten ainda.")
                    } else {
                        Text("Toque num backup para restaurar:", style = MaterialTheme.typography.titleSmall)
                        lista.forEach { arquivo ->
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable(enabled = ocupado == null) { restaurar(arquivo) }
                                    .padding(vertical = 8.dp),
                            ) {
                                Text(arquivo.name, style = MaterialTheme.typography.bodyLarge)
                                Text(
                                    listOfNotNull(
                                        arquivo.createdTime?.let { quando(it) },
                                        arquivo.size?.toLongOrNull()?.let { "${it / 1024} KB" },
                                    ).joinToString(" · "),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    private fun quando(iso: String): String? {
        return runCatching {
            DateUtils.getRelativeTimeSpanString(Instant.parse(iso).toEpochMilli()).toString()
        }.getOrNull()
    }
}
