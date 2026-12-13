package br.com.rotadagestao.ui.components

import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.Route
import androidx.compose.material.icons.outlined.Circle
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import br.com.rotadagestao.data.RouteService
import br.com.rotadagestao.domain.City
import br.com.rotadagestao.domain.CitySearch
import br.com.rotadagestao.domain.Formats
import br.com.rotadagestao.domain.RouteError
import br.com.rotadagestao.domain.RouteOutcome
import br.com.rotadagestao.domain.RouteResult
import br.com.rotadagestao.domain.RouteStage
import br.com.rotadagestao.domain.Tolls
import br.com.rotadagestao.ui.theme.LocalExtra
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

// =====================================================================
// Pedágios
// =====================================================================

/**
 * Bloco "Teve pedágio?" do cadastro de viagem.
 * [texts] = um texto por pedágio (vazio = ainda não preenchido). Lista vazia + [hasToll] false = sem pedágio.
 */
@Composable
fun TollsSection(
    hasToll: Boolean,
    texts: List<String>,
    showErrors: Boolean,
    onChange: (hasToll: Boolean, texts: List<String>) -> Unit
) {
    val ext = LocalExtra.current
    val input = Tolls.read(texts)
    var confirm by remember { mutableStateOf<Pair<String, () -> Unit>?>(null) }

    Column(Modifier.animateContentSize(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text("Teve pedágio?", style = MaterialTheme.typography.titleSmall)
        ChoiceChips(listOf(true, false), hasToll, { if (it) "Sim" else "Não" }, { yes ->
            if (yes) {
                onChange(true, texts.ifEmpty { listOf("") })
            } else {
                val filled = texts.count { it.isNotBlank() }
                if (filled > 0) {
                    confirm = ("Remover $filled pedágio(s) desta viagem, somando " + Formats.money(input.totalCents) +
                        "? Eles deixam de contar nos relatórios quando você salvar a viagem.") to { onChange(false, emptyList()) }
                } else onChange(false, emptyList())
            }
        })

        if (hasToll) {
            Text("Quantos pedágios?", style = MaterialTheme.typography.titleSmall)
            val count = texts.size
            ChoiceChips(listOf(1, 2, 3, 4), count.coerceIn(1, 4), { if (it == 4) "4 ou mais" else if (it == 1) "1 pedágio" else "$it pedágios" }, { n ->
                val target = if (n == 4) maxOf(4, count) else n
                val lost = Tolls.filledLost(texts, target)
                if (lost > 0) confirm = "Remover $lost valor(es) já preenchido(s)?" to { onChange(true, Tolls.resize(texts, target)) }
                else onChange(true, Tolls.resize(texts, target))
            })

            texts.forEachIndexed { i, t ->
                Row(verticalAlignment = Alignment.CenterVertically) {
                    MoneyField(
                        "Pedágio ${i + 1}", t,
                        { v -> onChange(true, texts.toMutableList().also { it[i] = v }) },
                        Modifier.weight(1f),
                        error = if (showErrors && i in input.invalid) "Informe o valor" else null
                    )
                    IconButton(onClick = {
                        val next = texts.toMutableList().also { it.removeAt(i) }
                        onChange(next.isNotEmpty(), next)
                    }) { Icon(Icons.Default.Close, "Remover pedágio ${i + 1}") }
                }
            }
            OutlinedButton(onClick = { onChange(true, texts + "") }) {
                Icon(Icons.Default.Add, null); Spacer(Modifier.width(6.dp)); Text("Adicionar pedágio")
            }
            Row(
                Modifier.fillMaxWidth().clip(MaterialTheme.shapes.medium)
                    .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.10f)).padding(14.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Total de pedágios", style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f))
                Text(Formats.money(input.totalCents), style = MaterialTheme.typography.titleMedium, color = ext.negative)
            }
            Text(
                "Cada pedágio fica salvo separado, ligado a esta viagem e ao caminhão, e entra nos relatórios. Não lance de novo em Despesas.",
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }

    confirm?.let { (text, action) ->
        ConfirmDialog(
            title = "Remover pedágios?", text = text, confirm = "Remover",
            onConfirm = { action(); confirm = null }, onDismiss = { confirm = null }
        )
    }
}

// =====================================================================
// Cálculo de rota pela estrada
// =====================================================================

private sealed class RouteUi {
    object Idle : RouteUi()
    data class Running(val stage: RouteStage, val note: String?) : RouteUi()
    data class Done(val result: RouteResult) : RouteUi()
    data class Failed(val error: RouteError, val detail: String?) : RouteUi()
}

/**
 * Calcula a distância pela estrada entre origem e destino, sem travar a tela.
 * A porcentagem mostra somente etapas concluídas de verdade; durante a consulta ao servidor,
 * que não informa andamento, aparece também uma barra indeterminada.
 */
@Composable
fun RouteCalcCard(from: City?, to: City?, onUse: (RouteResult) -> Unit, onManual: () -> Unit) {
    val ctx = LocalContext.current
    val ext = LocalExtra.current
    val scope = rememberCoroutineScope()
    var ui by remember(from?.ibge, to?.ibge) { mutableStateOf<RouteUi>(RouteUi.Idle) }
    var job by remember { mutableStateOf<Job?>(null) }

    fun start() {
        job?.cancel()
        ui = RouteUi.Running(RouteStage.COORDINATES, null)
        job = scope.launch {
            var stage = RouteStage.COORDINATES
            var note: String? = null
            val out = RouteService.calculate(
                ctx, from, to,
                onStage = { st -> stage = st; ui = RouteUi.Running(st, note) },
                onNote = { n -> note = n; ui = RouteUi.Running(stage, n) }
            )
            ui = when (out) {
                is RouteOutcome.Success -> RouteUi.Done(out.result)
                is RouteOutcome.Failure -> RouteUi.Failed(out.error, out.detail)
            }
        }
    }

    RCard {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Default.Route, null, tint = MaterialTheme.colorScheme.primary)
            Spacer(Modifier.width(8.dp))
            Text("Distância pela estrada", style = MaterialTheme.typography.titleSmall)
        }
        Text(
            (from?.label ?: "Origem não escolhida") + "  →  " + (to?.label ?: "Destino não escolhido"),
            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(top = 4.dp)
        )
        Spacer(Modifier.height(10.dp))

        when (val s = ui) {
            is RouteUi.Idle -> {
                if (from == null || to == null) {
                    Text("Escolha a origem e o destino na lista de cidades acima para calcular a rota.",
                        style = MaterialTheme.typography.bodySmall, color = ext.warning)
                } else {
                    val cached = remember(from.ibge, to.ibge) { RouteService.cached(ctx, from, to) }
                    if (cached != null) Text("Rota já calculada antes e salva no aparelho (não precisa de internet).",
                        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    else Text("Usa a internet só para esta consulta. Manual e hodômetro continuam funcionando sem internet.",
                        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Spacer(Modifier.height(8.dp))
                    Button(onClick = { start() }, modifier = Modifier.fillMaxWidth().height(50.dp), shape = MaterialTheme.shapes.medium) {
                        Text("Calcular rota")
                    }
                }
            }
            is RouteUi.Running -> RouteProgress(s.stage, s.note) { job?.cancel(); ui = RouteUi.Idle }
            is RouteUi.Done -> {
                val r = s.result
                Text("Rota calculada", style = MaterialTheme.typography.labelMedium, color = ext.positive)
                Text(Formats.km(r.km), style = MaterialTheme.typography.headlineSmall)
                Text("Tempo estimado: " + r.durationText + " (referência de carro; o caminhão pode levar mais)" +
                    (if (r.fromCache) " · salva no aparelho" else ""),
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                if (from != null && to != null) Text("Linha reta: " + Formats.km(CitySearch.straightLineKm(from, to)),
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Spacer(Modifier.height(8.dp))
                Button(onClick = { onUse(r) }, modifier = Modifier.fillMaxWidth().height(50.dp), shape = MaterialTheme.shapes.medium) {
                    Text("Usar " + Formats.km(r.km) + " nesta viagem")
                }
                Text("Depois de usar, você pode ajustar a quilometragem no campo abaixo.",
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 4.dp))
            }
            is RouteUi.Failed -> {
                Row(verticalAlignment = Alignment.Top) {
                    Icon(Icons.Default.ErrorOutline, null, tint = ext.negative)
                    Spacer(Modifier.width(8.dp))
                    Column {
                        Text("Não foi possível calcular", style = MaterialTheme.typography.titleSmall, color = ext.negative)
                        Text(s.error.message + (s.detail?.let { " ($it)" } ?: ""), style = MaterialTheme.typography.bodySmall)
                    }
                }
                Spacer(Modifier.height(10.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (s.error != RouteError.MISSING_CITY && s.error != RouteError.SAME_CITY) {
                        Button(onClick = { start() }, shape = MaterialTheme.shapes.medium) { Text("Tentar novamente") }
                    }
                    OutlinedButton(onClick = onManual, shape = MaterialTheme.shapes.medium) { Text("Digitar km manualmente") }
                }
            }
        }
    }
}

@Composable
private fun RouteProgress(stage: RouteStage, note: String?, onCancel: () -> Unit) {
    val pct = stage.startPercent
    val animated by animateFloatAsState(pct / 100f, tween(400), label = "rota")
    val pulse = rememberInfiniteTransition(label = "pulso")
    val alpha by pulse.animateFloat(0.35f, 1f, infiniteRepeatable(tween(700), RepeatMode.Reverse), label = "alpha")
    val ext = LocalExtra.current

    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(10.dp).alpha(alpha).clip(CircleShape).background(MaterialTheme.colorScheme.primary))
        Spacer(Modifier.width(8.dp))
        Text("Calculando rota...", style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f))
        Text("$pct%", fontSize = 26.sp, fontWeight = FontWeight.ExtraBold, color = MaterialTheme.colorScheme.primary)
    }
    Spacer(Modifier.height(8.dp))
    LinearProgressIndicator(
        progress = { animated },
        modifier = Modifier.fillMaxWidth().height(10.dp).clip(CircleShape),
        strokeCap = StrokeCap.Round,
        drawStopIndicator = {}
    )
    if (stage == RouteStage.QUERYING) {
        // O servidor não informa andamento: indicador indeterminado, sem inventar porcentagem.
        Spacer(Modifier.height(4.dp))
        LinearProgressIndicator(Modifier.fillMaxWidth().height(3.dp).clip(CircleShape), color = MaterialTheme.colorScheme.primary.copy(alpha = 0.6f))
    }
    Spacer(Modifier.height(8.dp))
    Text(stage.detail, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    if (note != null) Text(note, style = MaterialTheme.typography.bodySmall, color = ext.warning, modifier = Modifier.padding(top = 4.dp))
    Spacer(Modifier.height(8.dp))
    RouteStage.entries.forEach { st ->
        val done = st.ordinal < stage.ordinal
        val current = st == stage
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(vertical = 2.dp)) {
            Icon(
                if (done) Icons.Default.CheckCircle else Icons.Outlined.Circle, null,
                tint = when { done -> ext.positive; current -> MaterialTheme.colorScheme.primary; else -> MaterialTheme.colorScheme.outline },
                modifier = Modifier.size(16.dp).alpha(if (current) alpha else 1f)
            )
            Spacer(Modifier.width(8.dp))
            Text(
                "${st.ordinal + 1}. ${st.label}", style = MaterialTheme.typography.bodySmall,
                color = if (done || current) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
                fontWeight = if (current) FontWeight.SemiBold else FontWeight.Normal
            )
        }
    }
    TextButton(onClick = onCancel) { Text("Cancelar") }
}
