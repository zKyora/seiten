package dev.kyora.seiten.obra

import androidx.compose.ui.unit.sp
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.draw.clip
import androidx.compose.ui.Alignment
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.clickable
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import dev.kyora.seiten.stats.StatusLeitura
import dev.kyora.seiten.ui.Folha
import dev.kyora.seiten.ui.LinhaFolha
import eu.kanade.tachiyomi.util.system.toast
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import mihon.app.di.appGraph
import mihon.icons.materialsymbols.MaterialSymbols
import mihon.icons.materialsymbols.rounded.Delete
import mihon.icons.materialsymbols.rounded.KeyboardArrowDown
import tachiyomi.data.seiten.SeitenRepository.Meta
import kotlin.math.roundToInt

/**
 * Torii: status de leitura, nota e tags da obra, logo abaixo dos botões da tela da obra.
 * A anotação continua sendo a "nota" do próprio Mihon, na descrição.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ObraTorii(
    mangaId: Long,
    favorita: Boolean,
    onRemover: () -> Unit,
    modifier: Modifier = Modifier,
    textoContinuar: String? = null,
    onContinuar: () -> Unit = {},
) {
    val context = LocalContext.current
    val repo = remember { context.appGraph.seitenRepository }
    val statusCategorias = remember { context.appGraph.statusCategorias }
    val statusAtual by remember(mangaId) { statusCategorias.observar(mangaId) }.collectAsState(null)
    val scope = rememberCoroutineScope()
    val meta by remember(mangaId) { repo.observarMeta(mangaId) }.collectAsState(Meta())

    var menuStatus by remember { mutableStateOf(false) }
    var editarNota by remember { mutableStateOf(false) }
    var editarTags by remember { mutableStateOf(false) }

    fun salvar(nova: Meta) {
        scope.launch {
            runCatching { withContext(Dispatchers.IO) { repo.salvarMeta(mangaId, nova) } }
                .onFailure { context.toast("Não consegui salvar: ${it.message ?: it.javaClass.simpleName}") }
        }
    }

    // Obra parecida que já está na biblioteca (mesmo título em outra fonte), para confirmar antes de duplicar
    var repetida by remember { mutableStateOf<Pair<StatusLeitura, List<String>>?>(null) }

    // Escolher um status coloca a obra na biblioteca, na seção desse status
    fun definirStatus(status: StatusLeitura, conferirRepetida: Boolean = true) {
        scope.launch {
            runCatching {
                withContext(Dispatchers.IO) {
                    if (!favorita && conferirRepetida) {
                        val grafo = context.appGraph
                        val iguais = grafo.getManga.await(mangaId)
                            ?.let { grafo.getDuplicateLibraryManga(it) }
                            .orEmpty()
                        if (iguais.isNotEmpty()) {
                            repetida = status to iguais.map { d ->
                                val fonte = grafo.sourceManager.getOrStub(d.manga.source).name
                                "${d.manga.title} ($fonte, ${d.chapterCount} caps.)"
                            }
                            return@withContext
                        }
                    }
                    statusCategorias.definir(mangaId, status)
                }
            }.onFailure { context.toast("Não consegui mudar o status: ${it.message ?: it.javaClass.simpleName}") }
        }
    }

    repetida?.let { (status, iguais) ->
        AlertDialog(
            onDismissRequest = { repetida = null },
            title = { Text("Você já tem esta obra") },
            text = {
                Text(
                    "Já está na sua biblioteca por outra fonte:\n\n" + iguais.joinToString("\n") { "• $it" } +
                        "\n\nPara trocar de fonte sem duplicar, use Migrar na obra que você já tem.",
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    repetida = null
                    definirStatus(status, conferirRepetida = false)
                }) { Text("Adicionar mesmo assim") }
            },
            dismissButton = { TextButton(onClick = { repetida = null }) { Text("Cancelar") } },
        )
    }

    Column(
        modifier = modifier.padding(horizontal = 16.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        // Botão grande "Continuar · Cap. X", como no Seiten antigo
        if (textoContinuar != null) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .clip(RoundedCornerShape(24.dp))
                    .background(MaterialTheme.colorScheme.primary)
                    .clickable(onClick = onContinuar),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    textoContinuar,
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.ExtraBold,
                    fontSize = 15.sp,
                    color = MaterialTheme.colorScheme.onPrimary,
                )
            }
        }

        // Cartão com Status, Sua nota e Tags
        val status = if (favorita) statusAtual else null
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(18.dp))
                .background(MaterialTheme.colorScheme.surfaceContainer)
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Campo(
                    rotulo = "Status",
                    valor = status?.nome ?: "Adicionar",
                    destaque = status == null,
                    modifier = Modifier.weight(1f),
                    onClick = { menuStatus = true },
                )
                Campo(
                    rotulo = "Sua nota",
                    valor = meta.nota?.let { "$it / 10" } ?: "Dar nota",
                    modifier = Modifier.weight(1f),
                    onClick = { editarNota = true },
                )
                Campo(
                    rotulo = "Tags",
                    valor = if (meta.tags.isEmpty()) "Adicionar" else "${meta.tags.size}",
                    modifier = Modifier.weight(1f),
                    onClick = { editarTags = true },
                )
            }
            if (!favorita) {
                Text(
                    "Esta obra não está na sua biblioteca. Escolha um status para adicionar.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            if (meta.tags.isNotEmpty()) {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    meta.tags.forEach { tag ->
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(15.dp))
                                .background(MaterialTheme.colorScheme.surfaceContainerHighest)
                                .clickable { editarTags = true }
                                .padding(horizontal = 10.dp, vertical = 6.dp),
                        ) {
                            Text(tag, style = MaterialTheme.typography.labelMedium)
                        }
                    }
                }
            }
        }
    }

    // Torii: o status abre numa folha, como as outras escolhas da obra, em vez do menu suspenso do Mihon
    if (menuStatus) {
        Folha(titulo = "Status", aoFechar = { menuStatus = false }) {
            StatusLeitura.entries.forEach { s ->
                LinhaFolha(
                    texto = s.nome,
                    marcado = favorita && s == statusAtual,
                    onClick = {
                        menuStatus = false
                        definirStatus(s)
                    },
                )
            }
            if (favorita) {
                LinhaFolha(
                    texto = "Remover da biblioteca",
                    icone = MaterialSymbols.Rounded.Delete,
                    onClick = {
                        menuStatus = false
                        onRemover()
                    },
                )
            }
        }
    }

    if (editarNota) {
        NotaDialog(
            inicial = meta.nota,
            onFechar = { editarNota = false },
            onSalvar = { nota ->
                editarNota = false
                salvar(meta.copy(nota = nota))
            },
        )
    }
    if (editarTags) {
        val sugestoes by produceState(emptyList<String>()) { value = runCatching { repo.todasTags() }.getOrDefault(emptyList()) }
        TagsDialog(
            inicial = meta.tags,
            sugestoes = sugestoes,
            onFechar = { editarTags = false },
            onSalvar = { tags ->
                editarTags = false
                salvar(meta.copy(tags = tags))
            },
        )
    }
}

@Composable
private fun Campo(
    rotulo: String,
    valor: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    destaque: Boolean = false,
) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(10.dp))
            .clickable(onClick = onClick)
            .heightIn(min = 48.dp)
            .padding(4.dp),
        verticalArrangement = Arrangement.spacedBy(2.dp, Alignment.CenterVertically),
    ) {
        Text(rotulo, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                valor,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.Bold,
                color = if (destaque) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f, fill = false),
            )
            Icon(
                imageVector = MaterialSymbols.Rounded.KeyboardArrowDown,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(18.dp),
            )
        }
    }
}

@Composable
private fun NotaDialog(inicial: Int?, onFechar: () -> Unit, onSalvar: (Int?) -> Unit) {
    var valor by remember { mutableFloatStateOf((inicial ?: 7).toFloat()) }
    AlertDialog(
        onDismissRequest = onFechar,
        title = { Text("Nota: ${valor.roundToInt()}") },
        text = {
            Slider(value = valor, onValueChange = { valor = it }, valueRange = 0f..10f, steps = 9)
        },
        confirmButton = { TextButton(onClick = { onSalvar(valor.roundToInt()) }) { Text("Salvar") } },
        dismissButton = {
            Row {
                if (inicial != null) TextButton(onClick = { onSalvar(null) }) { Text("Remover") }
                TextButton(onClick = onFechar) { Text("Cancelar") }
            }
        },
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun TagsDialog(
    inicial: List<String>,
    sugestoes: List<String>,
    onFechar: () -> Unit,
    onSalvar: (List<String>) -> Unit,
) {
    val tags = remember { mutableStateListOf<String>().apply { addAll(inicial) } }
    var texto by remember { mutableStateOf("") }

    fun adicionar(t: String) {
        val limpo = t.trim().removePrefix("#").trim()
        if (limpo.isNotEmpty() && tags.none { it.equals(limpo, ignoreCase = true) }) tags.add(limpo)
        texto = ""
    }

    AlertDialog(
        onDismissRequest = onFechar,
        title = { Text("Tags") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                OutlinedTextField(
                    value = texto,
                    onValueChange = { novo ->
                        if (novo.endsWith(",")) adicionar(novo.dropLast(1)) else texto = novo
                    },
                    label = { Text("Nova tag") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                    keyboardActions = KeyboardActions(onDone = { adicionar(texto) }),
                    modifier = Modifier.fillMaxWidth(),
                )
                if (tags.isNotEmpty()) {
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        tags.toList().forEach { t ->
                            FilterChip(selected = true, onClick = { tags.remove(t) }, label = { Text("#$t  ✕") })
                        }
                    }
                }
                val livres = sugestoes.filter { s -> tags.none { it.equals(s, ignoreCase = true) } }.take(12)
                if (livres.isNotEmpty()) {
                    Text("Já usadas", style = MaterialTheme.typography.labelMedium)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        livres.forEach { s ->
                            FilterChip(selected = false, onClick = { adicionar(s) }, label = { Text("#$s") })
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = {
                if (texto.isNotBlank()) adicionar(texto)
                onSalvar(tags.toList())
            }) { Text("Salvar") }
        },
        dismissButton = { TextButton(onClick = onFechar) { Text("Cancelar") } },
    )
}
