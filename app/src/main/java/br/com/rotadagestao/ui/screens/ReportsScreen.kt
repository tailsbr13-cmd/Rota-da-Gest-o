@file:OptIn(ExperimentalMaterial3Api::class)

package br.com.rotadagestao.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import br.com.rotadagestao.domain.DayRange
import br.com.rotadagestao.domain.FinanceCalculator
import br.com.rotadagestao.domain.Formats
import br.com.rotadagestao.domain.yearMonthKey
import br.com.rotadagestao.ui.AppViewModel
import br.com.rotadagestao.ui.components.ChoiceChips
import br.com.rotadagestao.ui.components.FormColumn
import br.com.rotadagestao.ui.components.HeroCard
import br.com.rotadagestao.ui.components.KeyValue
import br.com.rotadagestao.ui.components.PrimaryButton
import br.com.rotadagestao.ui.components.RCard
import br.com.rotadagestao.ui.components.ScreenScaffold
import br.com.rotadagestao.ui.components.SectionTitle
import br.com.rotadagestao.ui.components.TruckFilter
import br.com.rotadagestao.ui.theme.LocalExtra
import br.com.rotadagestao.util.PdfExporter
import br.com.rotadagestao.util.PdfReport
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.LocalDate
import java.time.YearMonth

private enum class ReportMode(val label: String) { MONTH("Mês"), YEAR("Ano") }

@Composable
fun ReportsScreen(vm: AppViewModel) {
    val data by vm.data.collectAsStateWithLifecycle()
    val openReport by vm.openReport.collectAsStateWithLifecycle()
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val ext = LocalExtra.current
    val now = YearMonth.now()

    var year by rememberSaveable { mutableStateOf(now.year) }
    var month by rememberSaveable { mutableStateOf(now.monthValue) }
    var mode by rememberSaveable { mutableStateOf(ReportMode.MONTH) }
    var truckId by rememberSaveable { mutableStateOf<Long?>(null) }
    var busy by rememberSaveable { mutableStateOf(false) }

    // Aberto pela notificação de fechamento
    LaunchedEffect(openReport) {
        openReport?.let { ym -> year = ym.year; month = ym.monthValue; mode = ReportMode.MONTH; truckId = null; vm.reportOpened() }
    }

    val ym = YearMonth.of(year, month)
    val range = if (mode == ReportMode.MONTH) DayRange.of(ym)
    else DayRange(LocalDate.of(year, 1, 1).toEpochDay(), LocalDate.of(year, 12, 31).toEpochDay())
    val periodLabel = if (mode == ReportMode.MONTH) Formats.monthTitle(year, month) else "Ano $year"
    val s = FinanceCalculator.summarize(data.ledger, range, truckId)
    val closing = if (mode == ReportMode.MONTH && truckId == null) data.closings.firstOrNull { it.periodKey == yearMonthKey(ym) } else null
    val truck = data.truck(truckId)

    ScreenScaffold(title = "Relatórios") { pad ->
        FormColumn(pad) {
            ChoiceChips(ReportMode.entries.toList(), mode, { it.label }, { mode = it })
            RCard {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = {
                        if (mode == ReportMode.MONTH) { val p = ym.minusMonths(1); year = p.year; month = p.monthValue } else year -= 1
                    }) { Icon(Icons.AutoMirrored.Filled.KeyboardArrowLeft, "Anterior") }
                    Text(periodLabel, style = MaterialTheme.typography.titleMedium, textAlign = TextAlign.Center, modifier = Modifier.weight(1f))
                    IconButton(onClick = {
                        if (mode == ReportMode.MONTH) { val n = ym.plusMonths(1); year = n.year; month = n.monthValue } else year += 1
                    }) { Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, "Próximo") }
                }
            }
            if (data.trucks.isNotEmpty()) TruckFilter(data.trucks, truckId, { truckId = it })

            // Situação do fechamento
            if (mode == ReportMode.MONTH) {
                val status = when {
                    !ym.isBefore(now) -> "Mês em andamento — valores parciais"
                    closing != null -> "Fechado em " + Formats.date(LocalDate.ofEpochDay(closing.createdAt / 86_400_000L).toEpochDay())
                    else -> "Mês encerrado"
                }
                Text(status, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            if (closing != null && closing.modifiedAfter) {
                RCard {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Default.WarningAmber, null, tint = ext.warning)
                        Spacer(Modifier.padding(4.dp))
                        Text("Houve alteração em lançamentos deste mês depois do fechamento" +
                            (closing.modifiedAt?.let { " (" + Formats.date(Math.floorDiv(it, 86_400_000L)) + ")" } ?: "") +
                            ". Os valores abaixo já estão atualizados.", style = MaterialTheme.typography.bodySmall)
                    }
                    Spacer(Modifier.height(6.dp))
                    KeyValue("Resultado no fechamento original", Formats.money(closing.resultCents))
                    KeyValue("Resultado atualizado", Formats.money(s.cashResultCents), bold = true)
                }
            }

            HeroCard(
                "Resultado operacional — " + (truck?.label ?: "toda a frota"),
                Formats.money(s.cashResultCents), s.cashResultCents >= 0,
                "Considerando fretes contratados: " + Formats.money(s.contractedResultCents)
            )

            RCard {
                SectionTitle("Fechamento " + (if (mode == ReportMode.MONTH) "de " + Formats.monthName(month) else "do ano"))
                KeyValue("Receita bruta", Formats.money(s.grossCents))
                KeyValue("Valores recebidos", Formats.money(s.receivedCents), ext.positive)
                KeyValue("Valores pendentes", Formats.money(s.pendingCents), ext.warning)
                HorizontalDivider(Modifier.padding(vertical = 6.dp))
                KeyValue("Combustível", Formats.money(s.fuelCents), ext.negative)
                KeyValue("Pedágios", Formats.money(s.tollCents), ext.negative)
                KeyValue("Manutenção", Formats.money(s.maintenanceCents), ext.negative)
                KeyValue("Outras despesas", Formats.money(s.otherCents), ext.negative)
                KeyValue("Custos diretos", Formats.money(s.directCostsCents))
                KeyValue("Despesas operacionais", Formats.money(s.operationalCostsCents))
                HorizontalDivider(Modifier.padding(vertical = 6.dp))
                KeyValue("Quilometragem percorrida", Formats.km(s.km))
                KeyValue("Quantidade de viagens", s.tripCount.toString())
                KeyValue("Média de consumo", s.avgKmPerLiter?.let { Formats.decimal(it, 2) + " km/L" } ?: "dados insuficientes")
                KeyValue("Custo por km", s.costPerKmCents?.let { Formats.money(it) } ?: "—")
                if (s.personalCents > 0) KeyValue("Despesas pessoais (separadas)", Formats.money(s.personalCents))
                HorizontalDivider(Modifier.padding(vertical = 6.dp))
                KeyValue("Resultado operacional", Formats.money(s.cashResultCents), if (s.cashResultCents >= 0) ext.positive else ext.negative, bold = true)
            }

            PrimaryButton(if (busy) "Gerando PDF…" else "Exportar PDF e compartilhar", enabled = !busy, icon = Icons.Default.PictureAsPdf, onClick = {
                busy = true
                scope.launch {
                    try {
                        val monthly = if (mode == ReportMode.MONTH) FinanceCalculator.monthlySeries(data.ledger, ym, 6, truckId)
                        else (1..12).map { m -> YearMonth.of(year, m) to FinanceCalculator.summarize(data.ledger, DayRange.of(YearMonth.of(year, m)), truckId) }
                        val report = PdfReport(
                            title = "Relatório financeiro",
                            truckLabel = truck?.label ?: "Toda a frota (consolidado)",
                            truckDetails = truck?.let { t -> listOf(t.brand, t.model, t.year?.toString()).filter { !it.isNullOrBlank() }.joinToString(" ").ifBlank { null } },
                            periodLabel = periodLabel,
                            summary = s,
                            monthly = monthly,
                            note = if (closing?.modifiedAfter == true) "Atenção: lançamentos alterados após o fechamento do mês." else null
                        )
                        val file = withContext(Dispatchers.IO) { PdfExporter.create(ctx, report) }
                        PdfExporter.share(ctx, file)
                    } catch (e: Exception) {
                        vm.toast("Não foi possível gerar o PDF: " + (e.message ?: ""))
                    } finally {
                        busy = false
                    }
                }
            })

            SectionTitle("Histórico mensal")
            val history = (0 until 12).map { now.minusMonths(it.toLong()) }
            RCard {
                history.forEach { h ->
                    val hs = FinanceCalculator.summarize(data.ledger, DayRange.of(h), truckId)
                    val c = data.closings.firstOrNull { it.periodKey == yearMonthKey(h) }
                    Row(
                        Modifier.fillMaxWidth().padding(vertical = 2.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(Modifier.weight(1f)) {
                            Text(Formats.monthTitle(h.year, h.monthValue), style = MaterialTheme.typography.bodyMedium)
                            Text(
                                "${hs.tripCount} viagens · " + Formats.km(hs.km) + (if (c?.modifiedAfter == true) " · alterado após fechamento" else ""),
                                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Text(Formats.money(hs.cashResultCents), color = if (hs.cashResultCents >= 0) ext.positive else ext.negative)
                        IconButton(onClick = { year = h.year; month = h.monthValue; mode = ReportMode.MONTH }) {
                            Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, "Abrir")
                        }
                    }
                }
            }
            Text("Para consultar meses mais antigos, use as setas no topo. O histórico nunca é apagado automaticamente.",
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Spacer(Modifier.height(24.dp))
        }
    }
}
