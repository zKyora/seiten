package dev.kyora.seiten.stats

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import mihon.app.di.appGraph
import java.time.LocalDate

private data class Dados(val ritmo: Ritmo, val status: Map<String, Long>)

/** Torii: seção "Ritmo de leitura" no topo das estatísticas. */
@Composable
fun RitmoSection(modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val dados by produceState<Dados?>(null) {
        value = withContext(Dispatchers.IO) {
            runCatching {
                val repo = context.appGraph.seitenRepository
                val hoje = LocalDate.now()
                Dados(
                    ritmo = calcularRitmo(repo.dias(), repo.generosDesde("${hoje.year}-01-01"), hoje),
                    status = context.appGraph.statusCategorias.contar()
                        .entries.associate { it.key.chave to it.value.toLong() },
                )
            }.getOrNull()
        }
    }
    val d = dados ?: return
    val r = d.ritmo

    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 8.dp)
            .clip(RoundedCornerShape(16.dp))
            .background(MaterialTheme.colorScheme.surfaceContainerHigh)
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Text("Ritmo de leitura", style = MaterialTheme.typography.titleMedium)

        Row(modifier = Modifier.fillMaxWidth()) {
            Numero(formatarTempo(r.hojeSegundos), "hoje", Modifier.weight(1f))
            Numero(formatarTempo(r.semanaSegundos), "7 dias", Modifier.weight(1f))
            Numero(formatarTempo(r.mesSegundos), "este mês", Modifier.weight(1f))
        }
        Row(modifier = Modifier.fillMaxWidth()) {
            Numero(dias(r.sequencia), "sequência", Modifier.weight(1f), destaque = r.sequencia > 0)
            Numero(dias(r.recorde), "recorde", Modifier.weight(1f))
            Numero(r.capitulosAno.toString(), "capítulos no ano", Modifier.weight(1f))
        }

        if (r.generosAno.isNotEmpty()) {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("Gêneros do ano", style = MaterialTheme.typography.labelLarge)
                val maior = r.generosAno.first().second.toFloat()
                r.generosAno.forEach { (genero, total) ->
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            genero,
                            style = MaterialTheme.typography.bodySmall,
                            modifier = Modifier.weight(0.35f),
                            maxLines = 1,
                        )
                        Row(modifier = Modifier.weight(0.55f)) {
                            Barra(fracao = total / maior)
                        }
                        Text(
                            total.toString(),
                            style = MaterialTheme.typography.bodySmall,
                            textAlign = TextAlign.End,
                            modifier = Modifier.weight(0.1f),
                        )
                    }
                }
            }
        }

        if (d.status.isNotEmpty()) {
            Row(modifier = Modifier.fillMaxWidth()) {
                StatusLeitura.entries.forEach { s ->
                    Numero((d.status[s.chave] ?: 0).toString(), s.nome.lowercase(), Modifier.weight(1f))
                }
            }
        }
    }
}

private fun dias(n: Int) = if (n == 1) "1 dia" else "$n dias"

@Composable
private fun Numero(valor: String, rotulo: String, modifier: Modifier = Modifier, destaque: Boolean = false) {
    Column(modifier = modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        Text(
            valor,
            style = MaterialTheme.typography.titleMedium,
            color = if (destaque) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
            textAlign = TextAlign.Center,
        )
        Text(
            rotulo,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
        )
    }
}

@Composable
private fun androidx.compose.foundation.layout.RowScope.Barra(fracao: Float) {
    val f = fracao.coerceIn(0.05f, 1f)
    androidx.compose.foundation.layout.Box(
        modifier = Modifier
            .weight(f)
            .padding(vertical = 4.dp)
            .clip(RoundedCornerShape(4.dp))
            .background(MaterialTheme.colorScheme.primary)
            .padding(vertical = 4.dp),
    )
    if (f < 1f) {
        androidx.compose.foundation.layout.Spacer(modifier = Modifier.weight(1f - f))
    }
}
