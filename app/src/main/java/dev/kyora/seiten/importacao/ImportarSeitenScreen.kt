package dev.kyora.seiten.importacao

import android.widget.Toast
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import cafe.adriel.voyager.navigator.LocalNavigator
import cafe.adriel.voyager.navigator.currentOrThrow
import eu.kanade.presentation.components.AppBar
import eu.kanade.presentation.more.settings.screen.data.RestoreBackupScreen
import eu.kanade.presentation.util.Screen
import eu.kanade.tachiyomi.data.backup.restore.BackupRestoreWorker
import eu.kanade.tachiyomi.util.system.toast
import eu.kanade.tachiyomi.util.system.workManager
import kotlinx.coroutines.launch
import mihon.app.di.appGraph
import tachiyomi.presentation.core.components.material.Scaffold

/**
 * Seiten: traz a biblioteca e os dados do Seiten antigo (servidor Suwayomi no PC) para o app novo.
 */
class ImportarSeitenScreen : Screen() {

    @Composable
    override fun Content() {
        val navigator = LocalNavigator.currentOrThrow
        val context = LocalContext.current
        val scope = rememberCoroutineScope()
        val importador = remember {
            val grafo = context.appGraph
            SeitenImportador(context, grafo.networkHelper, grafo.protoBuf, grafo.extensionStoreRepository)
        }

        var endereco by rememberSaveable { mutableStateOf(SeitenImportador.ENDERECO_PADRAO) }
        var trabalhando by remember { mutableStateOf(false) }
        var etapa by remember { mutableStateOf<String?>(null) }
        var erro by remember { mutableStateOf<String?>(null) }

        fun importar() {
            if (trabalhando) return
            scope.launch {
                if (BackupRestoreWorker.isRunning(context.workManager)) {
                    erro = "Já tem uma restauração em andamento. Espere ela terminar."
                    return@launch
                }
                trabalhando = true
                erro = null
                try {
                    val resultado = importador.importar(endereco) { etapa = it }
                    context.toast(
                        "Pronto: ${resultado.obrasComDados} obras com status, nota ou tags, " +
                            "${resultado.dias} dias de leitura e ${resultado.repositorios} repositório(s) de extensões.",
                        Toast.LENGTH_LONG,
                    )
                    navigator.replace(RestoreBackupScreen(resultado.arquivo.toString()))
                } catch (e: SeitenImportador.Erro) {
                    erro = e.message
                } catch (e: Exception) {
                    erro = "Deu erro ao importar: ${e.message ?: e.javaClass.simpleName}"
                } finally {
                    trabalhando = false
                    etapa = null
                }
            }
        }

        Scaffold(
            topBar = {
                AppBar(
                    title = "Importar do Seiten antigo",
                    navigateUp = navigator::pop,
                    scrollBehavior = it,
                )
            },
        ) { contentPadding ->
            Column(
                modifier = Modifier
                    .padding(contentPadding)
                    .verticalScroll(rememberScrollState())
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                Text(
                    "Traz do servidor Suwayomi do PC a biblioteca, os capítulos lidos, as categorias e o histórico, " +
                        "junto com o status, a nota, as tags, as anotações e as estatísticas do Seiten antigo.",
                    style = MaterialTheme.typography.bodyMedium,
                )
                Text(
                    "O PC precisa estar ligado com o Suwayomi aberto, e o celular na mesma rede Wi-Fi. " +
                        "Depois de buscar, abre a tela de restauração: confira e toque em Restaurar.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                OutlinedTextField(
                    value = endereco,
                    onValueChange = { endereco = it },
                    label = { Text("Endereço do servidor") },
                    singleLine = true,
                    enabled = !trabalhando,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri, imeAction = ImeAction.Go),
                    modifier = Modifier.fillMaxWidth(),
                )
                Button(
                    onClick = ::importar,
                    enabled = !trabalhando,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text("Buscar dados do Seiten antigo")
                }
                if (trabalhando) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
                        Text(etapa ?: "Conectando…", style = MaterialTheme.typography.bodyMedium)
                    }
                }
                erro?.let {
                    Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodyMedium)
                }
            }
        }
    }
}
