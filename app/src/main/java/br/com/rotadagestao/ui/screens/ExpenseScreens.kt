@file:OptIn(ExperimentalMaterial3Api::class)

package br.com.rotadagestao.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.EventRepeat
import androidx.compose.material.icons.filled.ReceiptLong
import androidx.compose.material.icons.filled.Save
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import br.com.rotadagestao.data.ExpenseEntity
import br.com.rotadagestao.data.MaintenanceEntity
import br.com.rotadagestao.data.RecurringExpenseEntity
import br.com.rotadagestao.data.TripEntity
import br.com.rotadagestao.data.TruckEntity
import br.com.rotadagestao.domain.ExpenseCategory
import br.com.rotadagestao.domain.Formats
import br.com.rotadagestao.domain.PaymentMethod
import br.com.rotadagestao.ui.AppViewModel
import br.com.rotadagestao.ui.components.Badge
import br.com.rotadagestao.ui.components.DateField
import br.com.rotadagestao.ui.components.DeleteAction
import br.com.rotadagestao.ui.components.Dropdown
import br.com.rotadagestao.ui.components.EmptyState
import br.com.rotadagestao.ui.components.Field
import br.com.rotadagestao.ui.components.FormColumn
import br.com.rotadagestao.ui.components.MoneyField
import br.com.rotadagestao.ui.components.NumberField
import br.com.rotadagestao.ui.components.PrimaryButton
import br.com.rotadagestao.ui.components.RCard
import br.com.rotadagestao.ui.components.ScreenScaffold
import br.com.rotadagestao.ui.components.SwitchRow
import br.com.rotadagestao.ui.components.TruckFilter
import br.com.rotadagestao.ui.theme.LocalExtra
import java.time.LocalDate

@Composable
fun ExpensesScreen(
    vm: AppViewModel,
    onNewExpense: () -> Unit, onOpenExpense: (Long) -> Unit,
    onNewMaint: () -> Unit, onOpenMaint: (Long) -> Unit,
    onNewRecurring: () -> Unit, onOpenRecurring: (Long) -> Unit
) {
    val data by vm.data.collectAsStateWithLifecycle()
    var tab by rememberSaveable { mutableIntStateOf(0) }
    var truckId by rememberSaveable { mutableStateOf<Long?>(null) }
    val ext = LocalExtra.current

    ScreenScaffold(
        title = "Despesas",
        floating = {
            val canAdd = tab == 0 || data.trucks.isNotEmpty()
            if (canAdd) ExtendedFloatingActionButton(
                onClick = when (tab) { 0 -> onNewExpense; 1 -> onNewMaint; else -> onNewRecurring },
                icon = { Icon(Icons.Default.Add, null) },
                text = { Text(when (tab) { 0 -> "Despesa"; 1 -> "Manutenção"; else -> "Recorrente" }) },
                containerColor = MaterialTheme.colorScheme.primary,
                contentColor = MaterialTheme.colorScheme.onPrimary
            )
        }
    ) { pad ->
        Column(Modifier.fillMaxSize().padding(pad)) {
            TabRow(selectedTabIndex = tab, containerColor = MaterialTheme.colorScheme.background) {
                Tab(tab == 0, { tab = 0 }, text = { Text("Despesas") })
                Tab(tab == 1, { tab = 1 }, text = { Text("Manutenção") })
                Tab(tab == 2, { tab = 2 }, text = { Text("Recorrentes") })
            }
            LazyColumn(
                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 96.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                if (data.trucks.isNotEmpty()) item { TruckFilter(data.trucks, truckId, { truckId = it }) }
                when (tab) {
                    0 -> {
                        val list = data.expenses.filter { truckId == null || it.truckId == truckId }
                        if (list.isEmpty()) item {
                            EmptyState(Icons.Default.ReceiptLong, "Nenhuma despesa", "Registre pedágios, alimentação, documentos e outras despesas. Combustível com litros fica em Viagens › Abastecimentos.")
                        }
                        items(list, key = { it.id }) { e ->
                            RCard(onClick = { onOpenExpense(e.id) }) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Column(Modifier.weight(1f)) {
                                        Text(e.category.label + (if (e.description.isNotBlank()) " · " + e.description else ""), style = MaterialTheme.typography.titleSmall)
                                        Text(
                                            Formats.date(e.day) + " · " + (data.truck(e.truckId)?.label ?: "Sem caminhão") +
                                                (data.trip(e.tripId)?.let { " · " + it.route } ?: ""),
                                            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    Text(Formats.money(e.amountCents), color = ext.negative, fontWeight = FontWeight.SemiBold)
                                }
                                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.padding(top = 4.dp)) {
                                    if (e.personal) Badge("Pessoal", MaterialTheme.colorScheme.onSurfaceVariant)
                                    if (e.recurringId != null) Badge("Recorrente", MaterialTheme.colorScheme.primary)
                                }
                            }
                        }
                    }
                    1 -> {
                        val list = data.maintenances.filter { truckId == null || it.truckId == truckId }
                        if (data.trucks.isEmpty()) item { EmptyState(Icons.Default.Build, "Nenhum caminhão", "Cadastre um caminhão em Ajustes › Caminhões.") }
                        else if (list.isEmpty()) item { EmptyState(Icons.Default.Build, "Nenhuma manutenção", "Registre serviços, oficina, km e a próxima manutenção prevista.") }
                        items(list, key = { it.id }) { m ->
                            val today = LocalDate.now().toEpochDay()
                            val truck = data.truck(m.truckId)
                            val dueByDate = m.nextDay != null && m.nextDay <= today
                            val dueByKm = m.nextKm != null && truck?.currentKm != null && truck.currentKm >= m.nextKm
                            RCard(onClick = { onOpenMaint(m.id) }) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Column(Modifier.weight(1f)) {
                                        Text(m.type + (if (m.description.isNotBlank()) " · " + m.description else ""), style = MaterialTheme.typography.titleSmall)
                                        Text(Formats.date(m.day) + " · " + (truck?.label ?: "") + (if (m.workshop.isNotBlank()) " · " + m.workshop else ""),
                                            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    }
                                    Text(Formats.money(m.amountCents), color = ext.negative, fontWeight = FontWeight.SemiBold)
                                }
                                val next = listOfNotNull(m.nextDay?.let { Formats.date(it) }, m.nextKm?.let { Formats.km(it) })
                                if (next.isNotEmpty()) {
                                    Spacer(Modifier.height(4.dp))
                                    Badge("Próxima: " + next.joinToString(" ou "), if (dueByDate || dueByKm) ext.warning else MaterialTheme.colorScheme.primary)
                                }
                            }
                        }
                    }
                    else -> {
                        item {
                            Text("Pagamentos mensais fixos (seguro, rastreador, parcelas). O app lança automaticamente cada mês, sem duplicar.",
                                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        val list = data.recurring.filter { truckId == null || it.truckId == truckId }
                        if (list.isEmpty()) item { EmptyState(Icons.Default.EventRepeat, "Nenhuma recorrência", "Ex.: seguro todo dia 10, parcela do caminhão todo dia 5.") }
                        items(list, key = { it.id }) { r ->
                            RCard(onClick = { onOpenRecurring(r.id) }) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Column(Modifier.weight(1f)) {
                                        Text(r.description, style = MaterialTheme.typography.titleSmall)
                                        Text(r.category.label + " · todo dia " + r.dayOfMonth + " · " + (data.truck(r.truckId)?.label ?: "Sem caminhão"),
                                            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    }
                                    Column(horizontalAlignment = Alignment.End) {
                                        Text(Formats.money(r.amountCents), fontWeight = FontWeight.SemiBold)
                                        Badge(if (r.active) "Ativa" else "Pausada", if (r.active) ext.positive else MaterialTheme.colorScheme.onSurfaceVariant)
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

// =====================================================================
// Despesa
// =====================================================================

@Composable
fun ExpenseFormScreen(vm: AppViewModel, id: Long, tripId: Long, onBack: () -> Unit) {
    val data by vm.data.collectAsStateWithLifecycle()
    val settings by vm.settings.collectAsStateWithLifecycle()
    val existing = data.expenses.firstOrNull { it.id == id }
    if (id > 0 && existing == null) { LoadingOrMissing(data.loaded, onBack); return }
    val trip0 = data.trip(existing?.tripId ?: tripId.takeIf { it > 0 })

    var truckId by remember {
        mutableStateOf(existing?.truckId ?: trip0?.truckId ?: if (existing == null) settings.lastTruckId?.takeIf { l -> data.trucks.any { it.id == l } } ?: data.trucks.firstOrNull()?.id else null)
    }
    var linkTrip by remember { mutableStateOf(existing?.tripId ?: trip0?.id) }
    var category by remember { mutableStateOf(existing?.category ?: if (trip0 != null) ExpenseCategory.TOLL else ExpenseCategory.OTHER) }
    var description by remember { mutableStateOf(existing?.description ?: "") }
    var amount by remember { mutableStateOf(existing?.amountCents?.let { Formats.moneyInput(it) } ?: "") }
    var day by remember { mutableStateOf<Long?>(existing?.day ?: trip0?.departureDay ?: LocalDate.now().toEpochDay()) }
    var method by remember { mutableStateOf(existing?.paymentMethod ?: PaymentMethod.PIX) }
    var notes by remember { mutableStateOf(existing?.notes ?: "") }
    var personal by remember { mutableStateOf(existing?.personal ?: false) }
    var showErrors by remember { mutableStateOf(false) }

    val cents = Formats.parseMoney(amount)
    val errAmount = if (cents == null || cents <= 0L) "Informe o valor" else null

    ScreenScaffold(
        title = if (existing != null) "Editar despesa" else "Nova despesa",
        onBack = onBack,
        actions = { if (existing != null) DeleteAction("esta despesa") { vm.deleteExpense(existing); onBack() } }
    ) { pad ->
        FormColumn(pad) {
            Dropdown("Categoria", ExpenseCategory.entries.toList(), category, { it.label }, { category = it })
            if (category == ExpenseCategory.FUEL) {
                Text("Dica: para controlar litros e média km/L, use Viagens › Abastecimentos. Não registre o mesmo abastecimento nos dois lugares.",
                    style = MaterialTheme.typography.bodySmall, color = LocalExtra.current.warning)
            }
            MoneyField("Valor", amount, { amount = it }, error = if (showErrors) errAmount else null)
            DateField("Data", day, { day = it })
            Field("Descrição", description, { description = it })
            Dropdown<TruckEntity?>(
                "Caminhão", listOf<TruckEntity?>(null) + data.trucks, data.truck(truckId),
                { it?.label ?: "Nenhum (despesa geral)" }, { truckId = it?.id; linkTrip = null },
                placeholder = "Nenhum (despesa geral)"
            )
            val tripOptions = data.trips.filter { truckId != null && it.truckId == truckId }.take(30)
            if (tripOptions.isNotEmpty()) Dropdown<TripEntity?>(
                "Viagem (opcional)", listOf<TripEntity?>(null) + tripOptions, data.trip(linkTrip),
                { it?.let { t -> Formats.date(t.departureDay) + " · " + t.route } ?: "Despesa independente" }, { linkTrip = it?.id },
                placeholder = "Despesa independente"
            )
            Dropdown("Forma de pagamento", PaymentMethod.entries.toList(), method, { it.label }, { method = it })
            SwitchRow("Despesa pessoal", personal, { personal = it }, "Fica separada e não entra no custo do caminhão")
            Field("Observações", notes, { notes = it }, singleLine = false)
            PrimaryButton("Salvar despesa", icon = Icons.Default.Save, onClick = {
                showErrors = true
                val d = day
                if (errAmount != null || cents == null || d == null) return@PrimaryButton
                vm.saveExpense(
                    ExpenseEntity(
                        id = existing?.id ?: 0L, truckId = truckId, tripId = linkTrip, category = category,
                        description = description.trim(), amountCents = cents, day = d, paymentMethod = method,
                        notes = notes.trim(), personal = personal,
                        recurringId = existing?.recurringId, recurringPeriod = existing?.recurringPeriod
                    )
                ) { vm.toast("Despesa salva"); onBack() }
            })
            Spacer(Modifier.height(24.dp))
        }
    }
}

// =====================================================================
// Manutenção
// =====================================================================

private val maintenanceTypes = listOf(
    "Preventiva", "Corretiva", "Troca de óleo", "Filtros", "Pneus", "Freios", "Suspensão",
    "Elétrica", "Motor", "Câmbio / embreagem", "Funilaria", "Revisão", "Outra"
)

@Composable
fun MaintenanceFormScreen(vm: AppViewModel, id: Long, onBack: () -> Unit) {
    val data by vm.data.collectAsStateWithLifecycle()
    val settings by vm.settings.collectAsStateWithLifecycle()
    val existing = data.maintenances.firstOrNull { it.id == id }
    if (id > 0 && existing == null) { LoadingOrMissing(data.loaded, onBack); return }

    var truckId by remember { mutableStateOf(existing?.truckId ?: settings.lastTruckId?.takeIf { l -> data.trucks.any { it.id == l } } ?: data.trucks.firstOrNull()?.id) }
    var type by remember { mutableStateOf(existing?.type ?: "Preventiva") }
    var description by remember { mutableStateOf(existing?.description ?: "") }
    var workshop by remember { mutableStateOf(existing?.workshop ?: "") }
    var amount by remember { mutableStateOf(existing?.amountCents?.let { Formats.moneyInput(it) } ?: "") }
    var day by remember { mutableStateOf<Long?>(existing?.day ?: LocalDate.now().toEpochDay()) }
    var odo by remember { mutableStateOf(existing?.odometer?.let { Formats.decimal(it) } ?: "") }
    var nextDay by remember { mutableStateOf(existing?.nextDay) }
    var nextKm by remember { mutableStateOf(existing?.nextKm?.let { Formats.decimal(it) } ?: "") }
    var notes by remember { mutableStateOf(existing?.notes ?: "") }
    var showErrors by remember { mutableStateOf(false) }

    val cents = Formats.parseMoney(amount)
    val errAmount = if (cents == null) "Informe o valor (pode ser 0)" else null
    val errTruck = if (truckId == null) "Escolha o caminhão" else null

    ScreenScaffold(
        title = if (existing != null) "Editar manutenção" else "Nova manutenção",
        onBack = onBack,
        actions = { if (existing != null) DeleteAction("esta manutenção") { vm.deleteMaintenance(existing); onBack() } }
    ) { pad ->
        FormColumn(pad) {
            Dropdown("Caminhão", data.trucks, data.truck(truckId), { it.label }, { truckId = it.id }, error = if (showErrors) errTruck else null)
            Dropdown("Tipo de manutenção", maintenanceTypes, type, { it }, { type = it })
            Field("Descrição do serviço", description, { description = it }, singleLine = false)
            Field("Oficina", workshop, { workshop = it })
            MoneyField("Valor", amount, { amount = it }, error = if (showErrors) errAmount else null)
            DateField("Data", day, { day = it })
            NumberField("Km do caminhão", odo, { odo = it }, suffix = "km")
            Text("Próxima manutenção prevista", style = MaterialTheme.typography.titleSmall)
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                DateField("Data", nextDay, { nextDay = it }, Modifier.weight(1f), allowClear = true)
                NumberField("ou km", nextKm, { nextKm = it }, Modifier.weight(1f), suffix = "km")
            }
            Field("Observações", notes, { notes = it }, singleLine = false)
            PrimaryButton("Salvar manutenção", icon = Icons.Default.Save, onClick = {
                showErrors = true
                val tId = truckId; val d = day
                if (errAmount != null || cents == null || tId == null || d == null) return@PrimaryButton
                vm.saveMaintenance(
                    MaintenanceEntity(
                        id = existing?.id ?: 0L, truckId = tId, type = type, description = description.trim(),
                        workshop = workshop.trim(), amountCents = cents, day = d, odometer = Formats.parseDecimal(odo),
                        nextDay = nextDay, nextKm = Formats.parseDecimal(nextKm), notes = notes.trim()
                    )
                ) { vm.toast("Manutenção salva"); onBack() }
            })
            Spacer(Modifier.height(24.dp))
        }
    }
}

// =====================================================================
// Despesa recorrente
// =====================================================================

@Composable
fun RecurringFormScreen(vm: AppViewModel, id: Long, onBack: () -> Unit) {
    val data by vm.data.collectAsStateWithLifecycle()
    val existing = data.recurring.firstOrNull { it.id == id }
    if (id > 0 && existing == null) { LoadingOrMissing(data.loaded, onBack); return }

    var truckId by remember { mutableStateOf(existing?.truckId ?: data.trucks.firstOrNull()?.id) }
    var category by remember { mutableStateOf(existing?.category ?: ExpenseCategory.INSURANCE) }
    var description by remember { mutableStateOf(existing?.description ?: "") }
    var amount by remember { mutableStateOf(existing?.amountCents?.let { Formats.moneyInput(it) } ?: "") }
    var dom by remember { mutableStateOf(existing?.dayOfMonth?.toString() ?: "10") }
    var start by remember { mutableStateOf<Long?>(existing?.startDay ?: LocalDate.now().toEpochDay()) }
    var end by remember { mutableStateOf(existing?.endDay) }
    var active by remember { mutableStateOf(existing?.active ?: true) }
    var method by remember { mutableStateOf(existing?.paymentMethod ?: PaymentMethod.TRANSFER) }
    var showErrors by remember { mutableStateOf(false) }

    val cents = Formats.parseMoney(amount)
    val day = dom.toIntOrNull()
    val errAmount = if (cents == null || cents <= 0L) "Informe o valor" else null
    val errDay = if (day == null || day !in 1..31) "Dia entre 1 e 31" else null
    val errDesc = if (description.isBlank()) "Dê um nome (ex.: Seguro do caminhão)" else null

    ScreenScaffold(
        title = if (existing != null) "Editar recorrência" else "Nova despesa recorrente",
        onBack = onBack,
        actions = { if (existing != null) DeleteAction("esta recorrência") { vm.deleteRecurring(existing); onBack() } }
    ) { pad ->
        FormColumn(pad) {
            Field("Nome", description, { description = it }, error = if (showErrors) errDesc else null)
            Dropdown("Categoria", ExpenseCategory.entries.toList(), category, { it.label }, { category = it })
            MoneyField("Valor mensal", amount, { amount = it }, error = if (showErrors) errAmount else null)
            NumberField("Dia do vencimento", dom, { dom = it.filter { c -> c.isDigit() }.take(2) }, error = if (showErrors) errDay else null,
                supporting = "Em meses mais curtos, usa o último dia do mês")
            Dropdown<TruckEntity?>(
                "Caminhão", listOf<TruckEntity?>(null) + data.trucks, data.truck(truckId),
                { it?.label ?: "Nenhum (despesa geral)" }, { truckId = it?.id }, placeholder = "Nenhum (despesa geral)"
            )
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                DateField("Início", start, { start = it }, Modifier.weight(1f))
                DateField("Fim (opcional)", end, { end = it }, Modifier.weight(1f), allowClear = true)
            }
            Dropdown("Forma de pagamento", PaymentMethod.entries.toList(), method, { it.label }, { method = it })
            SwitchRow("Recorrência ativa", active, { active = it }, "Desative para pausar ou cancelar. Lançamentos já feitos continuam no histórico.")
            PrimaryButton("Salvar", icon = Icons.Default.Save, onClick = {
                showErrors = true
                val s = start
                if (errAmount != null || errDay != null || errDesc != null || cents == null || day == null || s == null) return@PrimaryButton
                vm.saveRecurring(
                    RecurringExpenseEntity(
                        id = existing?.id ?: 0L, truckId = truckId, category = category, description = description.trim(),
                        amountCents = cents, dayOfMonth = day, startDay = s, endDay = end, active = active, paymentMethod = method
                    )
                ) { vm.toast("Recorrência salva. Os meses já vencidos foram lançados."); onBack() }
            })
            Spacer(Modifier.height(24.dp))
        }
    }
}
