@file:OptIn(ExperimentalLayoutApi::class)

package br.com.rotadagestao.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import br.com.rotadagestao.domain.Formats
import br.com.rotadagestao.ui.theme.LocalExtra
import kotlin.math.abs
import kotlin.math.max

data class BarGroup(val label: String, val values: List<Long>)

@Composable
private fun rememberProgress(key: Any?): Float {
    val anim = remember(key) { Animatable(0f) }
    LaunchedEffect(key) { anim.animateTo(1f, tween(700)) }
    return anim.value
}

@Composable
fun Legend(items: List<Pair<String, Color>>) {
    FlowRow(Modifier.fillMaxWidth().padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(14.dp)) {
        items.forEach { (label, color) ->
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(vertical = 2.dp)) {
                Box(Modifier.size(10.dp).clip(CircleShape).background(color))
                Spacer(Modifier.width(6.dp))
                Text(label, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

/** Barras agrupadas (ex.: receita x despesas por mês). Valores negativos são desenhados como zero. */
@Composable
fun GroupedBarChart(groups: List<BarGroup>, colors: List<Color>, legend: List<String>, height: Int = 170) {
    val maxV = max(1L, groups.flatMap { it.values }.maxOrNull() ?: 1L).toFloat()
    val p = rememberProgress(groups)
    val grid = MaterialTheme.colorScheme.outlineVariant
    Column {
        Text("Máx.: " + Formats.money(maxV.toLong()), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Row(Modifier.fillMaxWidth().height(height.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            groups.forEach { g ->
                Column(Modifier.weight(1f).fillMaxHeight(), horizontalAlignment = Alignment.CenterHorizontally) {
                    Canvas(Modifier.weight(1f).fillMaxWidth()) {
                        drawLine(grid, Offset(0f, size.height), Offset(size.width, size.height), 2f)
                        val n = g.values.size.coerceAtLeast(1)
                        val gap = size.width * 0.12f
                        val bw = (size.width - gap * (n + 1)) / n
                        g.values.forEachIndexed { i, v ->
                            val h = (v.coerceAtLeast(0L) / maxV) * size.height * p
                            drawRoundRect(
                                color = colors[i % colors.size],
                                topLeft = Offset(gap + i * (bw + gap), size.height - h),
                                size = Size(bw, h),
                                cornerRadius = CornerRadius(6f, 6f)
                            )
                        }
                    }
                    Text(g.label, style = MaterialTheme.typography.labelSmall, maxLines = 1, overflow = TextOverflow.Clip,
                        color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center, modifier = Modifier.padding(top = 4.dp))
                }
            }
        }
        Legend(legend.mapIndexed { i, s -> s to colors[i % colors.size] })
    }
}

/** Rosca de distribuição de despesas. */
@Composable
fun DonutChart(slices: List<Pair<String, Long>>, colors: List<Color>) {
    val total = slices.sumOf { it.second }.coerceAtLeast(1L).toFloat()
    val p = rememberProgress(slices)
    val track = MaterialTheme.colorScheme.outlineVariant
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(140.dp), contentAlignment = Alignment.Center) {
            Canvas(Modifier.size(140.dp)) {
                val stroke = size.minDimension * 0.16f
                val inset = stroke / 2
                val arcSize = Size(size.width - stroke, size.height - stroke)
                drawArc(track, 0f, 360f, false, Offset(inset, inset), arcSize, style = Stroke(stroke))
                var start = -90f
                slices.forEachIndexed { i, (_, v) ->
                    val sweep = v / total * 360f * p
                    if (sweep > 0f) drawArc(colors[i % colors.size], start, sweep, false, Offset(inset, inset), arcSize, style = Stroke(stroke))
                    start += sweep
                }
            }
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text("Total", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text(Formats.money(slices.sumOf { it.second }), style = MaterialTheme.typography.labelMedium)
            }
        }
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            slices.forEachIndexed { i, (label, v) ->
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.size(10.dp).clip(CircleShape).background(colors[i % colors.size]))
                    Spacer(Modifier.width(6.dp))
                    Column {
                        Text(label, style = MaterialTheme.typography.bodySmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        val pct = v / total * 100f
                        Text(Formats.money(v) + " · " + Formats.decimal(pct.toDouble(), 0) + "%", style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
        }
    }
}

/** Barras horizontais com sinal (ex.: resultado por caminhão). */
@Composable
fun SignedHBarChart(items: List<Pair<String, Long>>) {
    val maxAbs = max(1L, items.maxOfOrNull { abs(it.second) } ?: 1L).toFloat()
    val p = rememberProgress(items)
    val ext = LocalExtra.current
    val track = MaterialTheme.colorScheme.outlineVariant
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        items.forEach { (label, v) ->
            Column {
                Row {
                    Text(label, style = MaterialTheme.typography.bodySmall, modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(Formats.money(v), style = MaterialTheme.typography.labelMedium, color = if (v >= 0) ext.positive else ext.negative)
                }
                Spacer(Modifier.height(4.dp))
                Canvas(Modifier.fillMaxWidth().height(10.dp)) {
                    drawRoundRect(track, cornerRadius = CornerRadius(10f, 10f))
                    val w = abs(v) / maxAbs * size.width * p
                    drawRoundRect(if (v >= 0) ext.positive else ext.negative, size = Size(w, size.height), cornerRadius = CornerRadius(10f, 10f))
                }
            }
        }
    }
}
