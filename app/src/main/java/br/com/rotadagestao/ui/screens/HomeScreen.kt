@file:OptIn(ExperimentalMaterial3Api::class)

package br.com.rotadagestao.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.CallReceived
import androidx.compose.material.icons.filled.HourglassTop
import androidx.compose.material.icons.filled.LocalGasStation
import androidx.compose.material.icons.filled.LocalShipping
import androidx.compose.material.icons.filled.Route
import androidx.compose.material.icons.filled.Toll
import androidx.compose.material.icons.filled.TrendingUp
import androidx.compose.material.icons.filled.MoreHoriz
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import br.com.rotadagestao.domain.FinanceCalculator
import br.com.rotadagestao.domain.Formats
import br.com.rotadagestao.domain.Period
import br.com.rotadagestao.domain.UpdateDecision
import br.com.rotadagestao.update.CheckState
import br.com.rotadagestao.update.UpdateManager
import androidx.compose.material.icons.filled.Restore
import androidx.compose.material.icons.filled.SystemUpdate
import androidx.compose.ui.Alignment
import androidx.compose.ui.platform.LocalContext
import androidx.compose.foundation.layout.width
import br.com.rotadagestao.ui.AppViewModel
import br.com.rotadagestao.ui.DashboardFilter
import br.com.rotadagestao.ui.components.BarGroup
import br.com.rotadagestao.ui.components.BrandHeader
import br.com.rotadagestao.ui.components.DateField
import br.com.rotadagestao.ui.components.DonutChart
import br.com.rotadagestao.ui.components.EmptyState
import br.com.rotadagestao.ui.components.GroupedBarChart
import br.com.rotadagestao.ui.components.HeroCard
import br.com.rotadagestao.ui.components.RCard
import br.com.rotadagestao.ui.components.SectionTitle
import br.com.rotadagestao.ui.components.SignedHBarChart
import br.com.rotadagestao.ui.components.StatTile
import br.com.rotadagestao.ui.components.TruckFilter
import br.com.rotadagestao.ui.components.TwoColumns
import br.com.rotadagestao.ui.theme.Brand
import br.com.rotadagestao.ui.theme.LocalExtra
import java.time.LocalDate
import java.time.YearMonth

@Composable
fun HomeScreen(vm: AppViewModel, onNewTrip: () -> Unit, onNewTruck: () -> Unit, onOpenTrips: () -> Unit, onRestore: () -> Unit, onUpdates: () -> Unit) {
    val data by vm.data.collectAsStateWithLifecycle()
    val filter by vm.filter.collectAsStateWithLifecycle()
    val today = LocalDate.now()
    val ctx = LocalContext.current
    val ext = LocalExtra.current
    val updateCheck by UpdateManager.check.collectAsStateWithLifecycle()
    val health by UpdateManager.health.collectAsStateWithLifecycle()

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        floatingActionButton = {
            if (data.trucks.isNotEmpty()) ExtendedFloatingActionButton(
                onClick = onNewTrip,
                icon = { Icon(Icons.Default.Add, null) },
                text = { Text("Nova viagem") },
                containerColor = MaterialTheme.colorScheme.primary,
                contentColor = MaterialTheme.colorScheme.onPrimary
            )
        }
    ) { pad ->
        LazyColumn(
            Modifier.fillMaxSize().padding(pad),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 96.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item { BrandHeader("Sua estrada, suas conquistas.") }

            // Aviso de atualização (aparece mesmo com as notificações desativadas)
            val uc = updateCheck
            if (uc is CheckState.Done && uc.decision == UpdateDecision.AVAILABLE && uc.release != null) item {
                RCard(onClick = onUpdates) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Default.SystemUpdate, null, tint = MaterialTheme.colorScheme.primary)
                        Spacer(Modifier.width(10.dp))
                        Column(Modifier.weight(1f)) {
                            Text("Nova atualização disponível!", style = MaterialTheme.typography.titleSmall)
                            Text("Versão " + uc.release.versionName + " · toque para ver as novidades", style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
            }
            val h = health
            if (h != null && !h.ok) item {
                RCard(onClick = onRestore) {
                    Text("Atenção após a atualização", style = MaterialTheme.typography.titleSmall, color = ext.negative)
                    Text(h.message, style = MaterialTheme.typography.bodySmall)
                    TextButton(onClick = { UpdateManager.dismissHealth(ctx) }) { Text("Entendi") }
                }
            }

            if (data.loaded && data.trucks.isEmpty()) {
                item {
                    RCard {
                        EmptyState(
                            Icons.Default.LocalShipping, "Vamos começar",
                            "Cadastre seu primeiro caminhão para registrar viagens, abastecimentos e despesas.",
                            "Cadastrar caminhão", onNewTruck
                        )
                    }
                }
                // App vazio (primeira instalação ou reinstalação): oferece restaurar um backup.
                item {
                    RCard(onClick = onRestore) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Default.Restore, null, tint = MaterialTheme.colorScheme.primary)
                            Spacer(Modifier.width(10.dp))
                            Column(Modifier.weight(1f)) {
                                Text("Já usava o Rota da Gestão?", style = MaterialTheme.typography.titleSmall)
                                Text("Restaure seus dados a partir da pasta de backup ou de um arquivo.", style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                    }
                }
                return@LazyColumn
            }

            item { FilterBar(filter, data.trucks.isNotEmpty(), vm, today) }

            val range = filter.period.range(today)
            val s = FinanceCalculator.summarize(data.ledger, range, filter.truckId)

            item {
                HeroCard(
                    label = "Resultado operacional (dinheiro recebido − custos)",
                    value = Formats.money(s.cashResultCents),
                    positive = s.cashResultCents >= 0,
                    footer = "Considerando fretes contratados: " + Formats.money(s.contractedResultCents) +
                        " · " + filter.period.label(today)
                )
            }
            item {
                TwoColumns(
                    { m -> StatTile("Receita bruta", Formats.money(s.grossCents), m, Icons.Default.TrendingUp, hint = "${s.tripCount} viagens") },
                    { m -> StatTile("Recebido", Formats.money(s.receivedCents), m, Icons.Default.CallReceived, ext.positive) }
                )
            }
            item {
                TwoColumns(
                    { m -> StatTile("Fretes pendentes", Formats.money(s.pendingCents), m, Icons.Default.HourglassTop, ext.warning) },
                    { m -> StatTile("Quilometragem", Formats.km(s.km), m, Icons.Default.Route,
                        hint = s.revenuePerKmCents?.let { "Frete: " + Formats.money(it) + "/km" }) }
                )
            }
            item { SectionTitle("Despesas do período") }
            item {
                TwoColumns(
                    { m -> StatTile("Combustível", Formats.money(s.fuelCents), m, Icons.Default.LocalGasStation, ext.negative,
                        hint = s.avgKmPerLiter?.let { "Média: " + Formats.decimal(it, 2) + " km/L" } ?: "Média: dados insuficientes") },
                    { m -> StatTile("Manutenção", Formats.money(s.maintenanceCents), m, Icons.Default.Build, ext.negative) }
                )
            }
            item {
                TwoColumns(
                    { m -> StatTile("Pedágios", Formats.money(s.tollCents), m, Icons.Default.Toll, ext.negative) },
                    { m -> StatTile("Outras despesas", Formats.money(s.otherCents), m, Icons.Default.MoreHoriz, ext.negative) }
                )
            }
            if (s.personalCents > 0) item {
                Text(
                    "Despesas pessoais no período (fora do custo do caminhão): " + Formats.money(s.personalCents),
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            item { SectionTitle("Receitas x despesas") }
            item {
                RCard {
                    GroupedBarChart(
                        groups = listOf(
                            BarGroup("Contratado", listOf(s.grossCents, 0)),
                            BarGroup("Recebido", listOf(s.receivedCents, 0)),
                            BarGroup("Custos", listOf(0, s.totalCostsCents))
                        ),
                        colors = listOf(Brand.Electric, Brand.Negative),
                        legend = listOf("Receitas", "Despesas")
                    )
                }
            }

            item { SectionTitle("Evolução mensal (últimos 6 meses)") }
            item {
                val series = FinanceCalculator.monthlySeries(data.ledger, YearMonth.from(today), 6, filter.truckId)
                RCard {
                    GroupedBarChart(
                        groups = series.map { (ym, sum) -> BarGroup(Formats.monthName(ym.monthValue).take(3), listOf(sum.receivedCents, sum.totalCostsCents)) },
                        colors = listOf(Brand.Positive, Brand.Negative),
                        legend = listOf("Recebido", "Custos")
                    )
                    Spacer(Modifier.height(8.dp))
                    series.lastOrNull()?.let { (_, cur) ->
                        Text("Resultado deste mês: " + Formats.money(cur.cashResultCents), style = MaterialTheme.typography.bodySmall,
                            color = if (cur.cashResultCents >= 0) ext.positive else ext.negative)
                    }
                }
            }

            item { SectionTitle("Distribuição das despesas") }
            item {
                RCard {
                    val slices = s.byGroup().filter { it.value > 0 }.map { it.key.label to it.value }
                    if (slices.isEmpty()) Text("Nenhuma despesa no período.", color = MaterialTheme.colorScheme.onSurfaceVariant)
                    else DonutChart(slices, Brand.chart)
                }
            }

            if (filter.truckId == null && data.trucks.size > 1) {
                item { SectionTitle("Comparação entre caminhões") }
                item {
                    RCard {
                        SignedHBarChart(data.trucks.map { t ->
                            t.label to FinanceCalculator.summarize(data.ledger, range, t.id).cashResultCents
                        })
                        Spacer(Modifier.height(6.dp))
                        Text("Resultado operacional de cada caminhão no período.", style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }

            if (data.trips.isEmpty()) item {
                RCard(onClick = onNewTrip) {
                    Text("Nenhuma viagem registrada ainda", style = MaterialTheme.typography.titleSmall)
                    Text("Toque aqui para cadastrar a primeira. Os valores acima são atualizados automaticamente.",
                        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            } else item {
                TextButton(onClick = onOpenTrips) { Text("Ver todas as viagens") }
            }
        }
    }
}

@Composable
private fun FilterBar(filter: DashboardFilter, hasTrucks: Boolean, vm: AppViewModel, today: LocalDate) {
    var customOpen by remember { mutableStateOf(false) }
    var yearOpen by remember { mutableStateOf(false) }
    val data by vm.data.collectAsStateWithLifecycle()
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            item {
                FilterChip(filter.period == Period.CurrentMonth, { vm.setFilter(filter.copy(period = Period.CurrentMonth)) }, { Text("Mês atual") })
            }
            item {
                FilterChip(filter.period == Period.PreviousMonth, { vm.setFilter(filter.copy(period = Period.PreviousMonth)) }, { Text("Mês anterior") })
            }
            item {
                val p = filter.period
                FilterChip(p is Period.Year, { yearOpen = true }, { Text(if (p is Period.Year) "Ano ${p.year}" else "Ano") })
            }
            item {
                val p = filter.period
                FilterChip(p is Period.Custom, { customOpen = true }, { Text(if (p is Period.Custom) p.label(today) else "Personalizado") })
            }
        }
        if (hasTrucks) TruckFilter(data.trucks, filter.truckId, { vm.setFilter(filter.copy(truckId = it)) })
    }

    if (yearOpen) {
        AlertDialog(
            onDismissRequest = { yearOpen = false },
            title = { Text("Escolha o ano") },
            text = {
                Column {
                    (today.year downTo today.year - 5).forEach { y ->
                        TextButton(onClick = { vm.setFilter(filter.copy(period = Period.Year(y))); yearOpen = false }, modifier = Modifier.fillMaxWidth()) {
                            Text(y.toString())
                        }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { yearOpen = false }) { Text("Fechar") } }
        )
    }
    if (customOpen) {
        val cur = filter.period as? Period.Custom
        var start by remember { mutableStateOf<Long?>(cur?.startDay ?: today.withDayOfMonth(1).toEpochDay()) }
        var end by remember { mutableStateOf<Long?>(cur?.endDay ?: today.toEpochDay()) }
        AlertDialog(
            onDismissRequest = { customOpen = false },
            title = { Text("Período personalizado") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    DateField("De", start, { start = it })
                    DateField("Até", end, { end = it })
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    val a = start; val b = end
                    if (a != null && b != null) vm.setFilter(filter.copy(period = Period.Custom(a, b)))
                    customOpen = false
                }) { Text("Aplicar") }
            },
            dismissButton = { TextButton(onClick = { customOpen = false }) { Text("Cancelar") } }
        )
    }
}
