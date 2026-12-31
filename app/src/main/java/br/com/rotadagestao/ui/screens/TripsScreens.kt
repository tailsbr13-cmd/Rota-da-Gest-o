@file:OptIn(ExperimentalMaterial3Api::class)

package br.com.rotadagestao.ui.screens

import android.Manifest
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.GpsFixed
import androidx.compose.material.icons.filled.LocalGasStation
import androidx.compose.material.icons.filled.LocalShipping
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import br.com.rotadagestao.data.AppData
import br.com.rotadagestao.data.CityDatabase
import br.com.rotadagestao.data.FuelingEntity
import br.com.rotadagestao.data.TripEntity
import br.com.rotadagestao.domain.CitySearch
import br.com.rotadagestao.domain.FinanceCalculator
import br.com.rotadagestao.domain.Formats
import br.com.rotadagestao.domain.FuelCalculator
import br.com.rotadagestao.domain.KmMode
import br.com.rotadagestao.domain.PaymentMethod
import br.com.rotadagestao.domain.PaymentStatus
import br.com.rotadagestao.domain.Tolls
import br.com.rotadagestao.ui.AppViewModel
import br.com.rotadagestao.ui.components.Badge
import br.com.rotadagestao.ui.components.ChoiceChips
import br.com.rotadagestao.ui.components.RouteCalcCard
import br.com.rotadagestao.ui.components.TollsSection
import br.com.rotadagestao.ui.components.CityField
import br.com.rotadagestao.ui.components.DateField
import br.com.rotadagestao.ui.components.DeleteAction
import br.com.rotadagestao.ui.components.Dropdown
import br.com.rotadagestao.ui.components.EmptyState
import br.com.rotadagestao.ui.components.Field
import br.com.rotadagestao.ui.components.FormColumn
import br.com.rotadagestao.ui.components.KeyValue
import br.com.rotadagestao.ui.components.MoneyField
import br.com.rotadagestao.ui.components.NumberField
import br.com.rotadagestao.ui.components.PrimaryButton
import br.com.rotadagestao.ui.components.RCard
import br.com.rotadagestao.ui.components.ScreenScaffold
import br.com.rotadagestao.ui.components.SectionTitle
import br.com.rotadagestao.ui.components.SwitchRow
import br.com.rotadagestao.ui.components.TruckFilter
import br.com.rotadagestao.ui.theme.LocalExtra
import br.com.rotadagestao.work.GpsTracker
import java.time.LocalDate

// =====================================================================
// Lista: Viagens | Abastecimentos
// =====================================================================

@Composable
fun TripsScreen(
    vm: AppViewModel,
    onNewTrip: () -> Unit,
    onOpenTrip: (Long) -> Unit,
    onNewFuel: () -> Unit,
    onOpenFuel: (Long) -> Unit,
    onNewTruck: () -> Unit,
    initialTab: Int = 0
) {
    val data by vm.data.collectAsStateWithLifecycle()
    var tab by rememberSaveable { mutableIntStateOf(initialTab) }
    var truckId by rememberSaveable { mutableStateOf<Long?>(null) }

    ScreenScaffold(
        title = "Viagens",
        floating = {
            if (data.trucks.isNotEmpty()) ExtendedFloatingActionButton(
                onClick = if (tab == 0) onNewTrip else onNewFuel,
                icon = { Icon(Icons.Default.Add, null) },
                text = { Text(if (tab == 0) "Nova viagem" else "Abastecimento") },
                containerColor = MaterialTheme.colorScheme.primary,
                contentColor = MaterialTheme.colorScheme.onPrimary
            )
        }
    ) { pad ->
        Column(Modifier.fillMaxSize().padding(pad)) {
            TabRow(selectedTabIndex = tab, containerColor = MaterialTheme.colorScheme.background) {
                Tab(tab == 0, { tab = 0 }, text = { Text("Viagens") })
                Tab(tab == 1, { tab = 1 }, text = { Text("Abastecimentos") })
            }
            if (data.loaded && data.trucks.isEmpty()) {
                EmptyState(Icons.Default.LocalShipping, "Nenhum caminhão", "Cadastre um caminhão antes de registrar viagens.", "Cadastrar caminhão", onNewTruck)
                return@Column
            }
            LazyColumn(
                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 96.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                item { TruckFilter(data.trucks, truckId, { truckId = it }) }
                item { GpsCard() }
                if (tab == 0) {
                    val trips = data.trips.filter { truckId == null || it.truckId == truckId }
                    if (trips.isEmpty()) item {
                        EmptyState(Icons.Default.LocalShipping, "Nenhuma viagem", "Registre ida e volta separadamente. Cada trecho tem seus próprios valores.")
                    }
                    items(trips, key = { it.id }) { t -> TripCard(t, data) { onOpenTrip(t.id) } }
                } else {
                    val fuels = data.fuelings.filter { truckId == null || it.truckId == truckId }
                    item { ConsumptionCard(data, truckId) }
                    if (fuels.isEmpty()) item {
                        EmptyState(Icons.Default.LocalGasStation, "Nenhum abastecimento", "Marque \"tanque cheio\" e informe o hodômetro para calcular a média km/L.")
                    }
                    items(fuels, key = { it.id }) { f -> FuelCard(f, data) { onOpenFuel(f.id) } }
                }
            }
        }
    }
}

@Composable
private fun statusColor(s: PaymentStatus) = when (s) {
    PaymentStatus.RECEIVED -> LocalExtra.current.positive
    PaymentStatus.PARTIAL -> LocalExtra.current.warning
    PaymentStatus.PENDING -> LocalExtra.current.negative
}

@Composable
private fun TripCard(t: TripEntity, data: AppData, onClick: () -> Unit) {
    val r = FinanceCalculator.tripResult(t.toRec(), data.ledger)
    RCard(onClick = onClick) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(t.route, style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f))
            Badge(if (t.loaded) "Carregado" else "Vazio", if (t.loaded) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Spacer(Modifier.height(4.dp))
        Text(
            Formats.date(t.departureDay) + " · " + (data.truck(t.truckId)?.label ?: "") + (if (t.linkedTripId != null) " · ida/volta" else ""),
            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Spacer(Modifier.height(8.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(Formats.money(t.freightCents), style = MaterialTheme.typography.titleMedium)
                Text(Formats.km(t.km) + (r.perKmCents?.let { " · " + Formats.money(it) + "/km" } ?: ""),
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Badge(t.status.label, statusColor(t.status))
        }
    }
}

@Composable
private fun FuelCard(f: FuelingEntity, data: AppData, onClick: () -> Unit) {
    RCard(onClick = onClick) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(f.station.ifBlank { "Abastecimento" }, style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f))
            Text(Formats.money(f.totalCents), style = MaterialTheme.typography.titleSmall, color = LocalExtra.current.negative)
        }
        Text(
            Formats.date(f.day) + " · " + Formats.decimal(f.liters, 2) + " L × " + Formats.money(f.pricePerLiterCents) +
                (if (f.fullTank) " · tanque cheio" else "") + (f.odometer?.let { " · " + Formats.km(it) } ?: ""),
            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Text(
            (data.truck(f.truckId)?.label ?: "") + (data.trip(f.tripId)?.let { " · viagem " + it.route } ?: ""),
            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@Composable
private fun ConsumptionCard(data: AppData, truckId: Long?) {
    val fuels = data.fuelings.filter { truckId == null || it.truckId == truckId }.map { it.toRec() }
    val c = FuelCalculator.consumption(fuels, null)
    RCard {
        Text("Média de consumo (histórico)", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        if (c == null) {
            Text("Dados insuficientes", style = MaterialTheme.typography.titleMedium)
            Text("A média aparece após dois abastecimentos de tanque cheio com hodômetro informado.", style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant)
        } else {
            Text(Formats.decimal(c.kmPerLiter, 2) + " km/L", style = MaterialTheme.typography.titleLarge)
            Text(Formats.km(c.km) + " com " + Formats.decimal(c.liters, 1) + " L (tanque cheio a tanque cheio)", style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

// =====================================================================
// GPS
// =====================================================================

@Composable
fun GpsCard(onUse: ((Double) -> Unit)? = null) {
    val context = LocalContext.current
    val gps by GpsTracker.state.collectAsStateWithLifecycle()
    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { res ->
        if (res[Manifest.permission.ACCESS_FINE_LOCATION] == true) GpsTracker.start(context)
    }
    if (!gps.running && gps.meters <= 0.0 && onUse == null) return
    RCard {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Default.GpsFixed, null, tint = if (gps.running) LocalExtra.current.positive else MaterialTheme.colorScheme.onSurfaceVariant)
            Spacer(Modifier.width(8.dp))
            Text(
                when {
                    gps.running && gps.fixes == 0 -> "Aguardando sinal do GPS…"
                    gps.running -> "GPS medindo a viagem…"
                    else -> "Medir durante a viagem (GPS)"
                },
                style = MaterialTheme.typography.titleSmall
            )
        }
        if (gps.running && gps.fixes == 0) {
            Text("Ainda sem sinal de satélite. Em locais fechados pode demorar alguns minutos — a distância começa a contar quando o sinal chegar e o caminhão andar.",
                style = MaterialTheme.typography.bodySmall, color = LocalExtra.current.warning, modifier = Modifier.padding(top = 4.dp))
        }
        Text("Distância estimada pelo GPS: " + Formats.km(gps.km), style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(top = 6.dp))
        Text("É uma estimativa do celular. Revise antes de salvar — o hodômetro do caminhão é a medida oficial.",
            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Spacer(Modifier.height(8.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            if (gps.running) {
                OutlinedButton(onClick = { GpsTracker.stop(context) }) { Text("Parar") }
            } else {
                OutlinedButton(onClick = {
                    if (GpsTracker.hasPermission(context)) GpsTracker.start(context)
                    else {
                        val perms = mutableListOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION)
                        if (Build.VERSION.SDK_INT >= 33) perms += Manifest.permission.POST_NOTIFICATIONS
                        permission.launch(perms.toTypedArray())
                    }
                }) { Text(if (gps.meters > 0) "Recomeçar" else "Iniciar") }
                if (gps.meters > 0 && onUse == null) TextButton(onClick = { GpsTracker.reset(context) }) { Text("Descartar") }
            }
            if (onUse != null && gps.meters > 0) {
                TextButton(onClick = { onUse(Math.round(gps.km * 10) / 10.0) }) { Text("Usar este valor") }
            }
        }
    }
}

// =====================================================================
// Cadastro / edição de viagem
// =====================================================================

@Composable
fun TripFormScreen(vm: AppViewModel, id: Long, returnOf: Long, onBack: () -> Unit, onSavedWithFuel: (Long) -> Unit) {
    val data by vm.data.collectAsStateWithLifecycle()
    val settings by vm.settings.collectAsStateWithLifecycle()
    val existing = data.trip(id.takeIf { it > 0 })
    val returnBase = data.trip(returnOf.takeIf { it > 0 })
    if (id > 0 && existing == null) { LoadingOrMissing(data.loaded, onBack); return }

    val ctx = LocalContext.current
    val today = LocalDate.now().toEpochDay()
    // Estado do formulário (inicializado uma vez)
    var truckId by remember { mutableStateOf(existing?.truckId ?: returnBase?.truckId ?: settings.lastTruckId?.takeIf { l -> data.trucks.any { it.id == l } } ?: data.trucks.firstOrNull()?.id) }
    var departure by remember { mutableStateOf<Long?>(existing?.departureDay ?: returnBase?.arrivalDay ?: today) }
    var arrival by remember { mutableStateOf(existing?.arrivalDay) }
    // Cidades: texto exibido + cidade escolhida da base IBGE (nome, UF e código)
    var originText by remember { mutableStateOf(existing?.originLabel ?: returnBase?.destinationLabel ?: "") }
    var destinationText by remember { mutableStateOf(existing?.destinationLabel ?: returnBase?.originLabel ?: "") }
    var originCity by remember { mutableStateOf(CityDatabase.byIbge(existing?.originIbge ?: returnBase?.destinationIbge)) }
    var destinationCity by remember { mutableStateOf(CityDatabase.byIbge(existing?.destinationIbge ?: returnBase?.originIbge)) }
    val cities by CityDatabase.cities.collectAsStateWithLifecycle()
    LaunchedEffect(cities) {
        // Se a base terminou de carregar depois de abrir a tela, reconhece as cidades já gravadas.
        if (originCity == null) originCity = CityDatabase.byIbge(existing?.originIbge ?: returnBase?.destinationIbge)
        if (destinationCity == null) destinationCity = CityDatabase.byIbge(existing?.destinationIbge ?: returnBase?.originIbge)
    }
    val cityUsage = remember(data.trips) {
        (data.trips.mapNotNull { it.originIbge } + data.trips.mapNotNull { it.destinationIbge }).groupingBy { it }.eachCount()
    }
    var loaded by remember { mutableStateOf(existing?.loaded ?: true) }
    var kmMode by remember { mutableStateOf(existing?.kmMode ?: KmMode.MANUAL) }
    var kmText by remember { mutableStateOf(existing?.km?.takeIf { it > 0 }?.let { Formats.decimal(it) } ?: returnBase?.km?.takeIf { it > 0 }?.let { Formats.decimal(it) } ?: "") }
    var odoStart by remember { mutableStateOf(existing?.odoStart?.let { Formats.decimal(it) } ?: "") }
    var odoEnd by remember { mutableStateOf(existing?.odoEnd?.let { Formats.decimal(it) } ?: "") }
    var gpsKm by remember { mutableStateOf(existing?.gpsKm) }
    var freight by remember { mutableStateOf(existing?.freightCents?.takeIf { it > 0 }?.let { Formats.moneyInput(it) } ?: "") }
    var status by remember { mutableStateOf(existing?.status ?: PaymentStatus.PENDING) }
    var receivedText by remember { mutableStateOf(existing?.receivedCents?.takeIf { it > 0 }?.let { Formats.moneyInput(it) } ?: "") }
    var receivedDay by remember { mutableStateOf<Long?>(existing?.receivedDay ?: today) }
    var linked by remember { mutableStateOf(existing?.linkedTripId ?: returnBase?.id) }
    var notes by remember { mutableStateOf(existing?.notes ?: "") }
    var hadFuel by remember { mutableStateOf(false) }
    // Pedágios: recupera todos os já cadastrados ao editar
    val savedTolls = existing?.let { data.tollsOf(it.id) } ?: emptyList()
    var hasToll by remember { mutableStateOf(savedTolls.isNotEmpty()) }
    var tollTexts by remember { mutableStateOf(savedTolls.map { Formats.moneyInput(it.amountCents) }) }
    val tollInput = Tolls.read(tollTexts)
    var showErrors by remember { mutableStateOf(false) }

    // Prefill do hodômetro inicial com a km atual do caminhão
    val truck = data.truck(truckId)
    LaunchedEffect(kmMode, truckId) {
        if (odoStart.isEmpty() && kmMode == KmMode.ODOMETER && existing == null) {
            truck?.currentKm?.let { odoStart = Formats.decimal(it) }
        }
    }

    val odoKm = FinanceCalculator.odometerDistance(Formats.parseDecimal(odoStart), Formats.parseDecimal(odoEnd))
    val km: Double? = when (kmMode) {
        KmMode.ODOMETER -> odoKm
        else -> Formats.parseDecimal(kmText)
    }
    val freightCents = if (freight.isBlank()) 0L else Formats.parseMoney(freight)
    val receivedCents = if (receivedText.isBlank()) 0L else Formats.parseMoney(receivedText)

    val errTruck = if (truckId == null) "Escolha o caminhão" else null
    val errKm = when {
        kmMode == KmMode.ODOMETER && odoStart.isNotBlank() && odoEnd.isNotBlank() && odoKm == null -> "Km final menor que o inicial"
        km == null || km <= 0.0 -> "Informe a quilometragem"
        else -> null
    }
    val errFreight = if (freightCents == null) "Valor inválido" else null
    val errReceived = when {
        status != PaymentStatus.PARTIAL -> null
        receivedCents == null -> "Valor inválido"
        freightCents != null && receivedCents > freightCents -> "Maior que o frete"
        else -> null
    }
    val errArrival = if (arrival != null && departure != null && arrival!! < departure!!) "Chegada antes da saída" else null
    val errTolls = if (hasToll && !tollInput.isValid) "Preencha o valor de cada pedágio" else null
    val valid = listOf(errTruck, errKm, errFreight, errReceived, errArrival, errTolls).all { it == null } && departure != null

    ScreenScaffold(
        title = when { existing != null -> "Editar viagem"; returnBase != null -> "Cadastrar volta"; else -> "Nova viagem" },
        onBack = onBack,
        actions = { if (existing != null) DeleteAction("esta viagem") { vm.deleteTrip(existing); onBack() } }
    ) { pad ->
        FormColumn(pad) {
            if (returnBase != null) {
                Text("Volta de: " + returnBase.route + " (" + Formats.date(returnBase.departureDay) + "). Ela terá valores próprios e ficará ligada à ida.",
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Dropdown("Caminhão", data.trucks, truck, { it.label }, { truckId = it.id }, error = if (showErrors) errTruck else null)
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                DateField("Saída", departure, { departure = it }, Modifier.weight(1f))
                DateField("Chegada", arrival, { arrival = it }, Modifier.weight(1f), allowClear = true, error = errArrival)
            }
            CityField("Origem (cidade)", originText, originCity, { originText = it }, { originCity = it }, usage = cityUsage)
            CityField("Destino (cidade)", destinationText, destinationCity, { destinationText = it }, { destinationCity = it }, usage = cityUsage)
            ChoiceChips(listOf(true, false), loaded, { if (it) "Carregado" else "Vazio" }, { loaded = it })

            SectionTitle("Quilometragem")
            ChoiceChips(KmMode.entries.toList(), kmMode, { it.label }, { kmMode = it })
            when (kmMode) {
                KmMode.MANUAL -> NumberField("Km percorridos", kmText, { kmText = it }, suffix = "km", error = if (showErrors) errKm else null)
                KmMode.ODOMETER -> {
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        NumberField("Km inicial", odoStart, { odoStart = it }, Modifier.weight(1f))
                        NumberField("Km final", odoEnd, { odoEnd = it }, Modifier.weight(1f))
                    }
                    Text(
                        if (odoKm != null) "Distância calculada: " + Formats.km(odoKm) else (if (showErrors && errKm != null) errKm else "Informe o hodômetro no início e no fim do trecho."),
                        style = MaterialTheme.typography.bodyMedium,
                        color = if (odoKm == null && showErrors) LocalExtra.current.negative else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                KmMode.GPS -> {
                    RouteCalcCard(
                        from = originCity?.takeIf { it.label == originText } ?: CitySearch.resolve(cities, originText),
                        to = destinationCity?.takeIf { it.label == destinationText } ?: CitySearch.resolve(cities, destinationText),
                        onUse = { r -> gpsKm = r.km; kmText = Formats.decimal(r.km) },
                        onManual = { kmMode = KmMode.MANUAL }
                    )
                    Text("Ou meça a distância durante a viagem:", style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                    GpsCard(onUse = { v -> gpsKm = v; kmText = Formats.decimal(v) })
                    NumberField(
                        "Km efetivamente percorridos (revise)", kmText, { kmText = it }, suffix = "km",
                        error = if (showErrors) errKm else null,
                        supporting = gpsKm?.let { "Distância estimada (rota/GPS): " + Formats.km(it) }
                    )
                }
            }

            SectionTitle("Frete")
            MoneyField("Valor bruto do frete", freight, { freight = it }, error = errFreight,
                supporting = if (!loaded) "Viagem vazia pode ficar sem frete" else null)
            val perKm = if (freightCents != null && km != null) FinanceCalculator.valuePerKmCents(freightCents, km) else null
            if (perKm != null) Text("Valor por km: " + Formats.money(perKm), style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary)
            ChoiceChips(PaymentStatus.entries.toList(), status, { it.label }, { status = it })
            if (status == PaymentStatus.PARTIAL) MoneyField("Valor já recebido", receivedText, { receivedText = it }, error = errReceived)
            if (status != PaymentStatus.PENDING) DateField("Data do recebimento", receivedDay, { receivedDay = it })

            SectionTitle("Despesas da viagem")
            TollsSection(hasToll, tollTexts, showErrors) { yes, texts -> hasToll = yes; tollTexts = texts }

            val candidates = data.trips.filter { it.truckId == truckId && it.id != existing?.id }.take(30)
            if (candidates.isNotEmpty()) {
                SectionTitle("Ida e volta (opcional)")
                Dropdown<TripEntity?>(
                    "Ligar a outro trecho", listOf<TripEntity?>(null) + candidates, data.trip(linked),
                    { it?.let { t -> Formats.date(t.departureDay) + " · " + t.route } ?: "Nenhum" }, { linked = it?.id },
                    placeholder = "Nenhum"
                )
            }
            Field("Observações", notes, { notes = it }, singleLine = false)
            if (existing == null) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Checkbox(hadFuel, { hadFuel = it })
                    Text("Houve abastecimento nesta viagem (registrar em seguida)")
                }
            }
            if (showErrors && !valid) Text("Confira os campos destacados.", color = LocalExtra.current.negative)
            PrimaryButton("Salvar viagem", icon = Icons.Default.Save, onClick = {
                showErrors = true
                val tId = truckId
                val dep = departure
                if (!valid || tId == null || dep == null || km == null || freightCents == null) return@PrimaryButton
                val fc: Long = freightCents
                val rc: Long = when (status) {
                    PaymentStatus.RECEIVED -> fc
                    PaymentStatus.PARTIAL -> receivedCents ?: 0L
                    PaymentStatus.PENDING -> 0L
                }
                // Cidade escolhida na lista, ou reconhecida pelo texto digitado (quando não há ambiguidade).
                val oCity = originCity?.takeIf { it.label == originText } ?: CitySearch.resolve(cities, originText)
                val dCity = destinationCity?.takeIf { it.label == destinationText } ?: CitySearch.resolve(cities, destinationText)
                val entity = TripEntity(
                    id = existing?.id ?: 0L, truckId = tId, departureDay = dep, arrivalDay = arrival,
                    origin = oCity?.name ?: originText.trim(), originUf = oCity?.uf, originIbge = oCity?.ibge,
                    destination = dCity?.name ?: destinationText.trim(), destinationUf = dCity?.uf, destinationIbge = dCity?.ibge,
                    loaded = loaded, kmMode = kmMode,
                    odoStart = if (kmMode == KmMode.ODOMETER) Formats.parseDecimal(odoStart) else null,
                    odoEnd = if (kmMode == KmMode.ODOMETER) Formats.parseDecimal(odoEnd) else null,
                    gpsKm = if (kmMode == KmMode.GPS) gpsKm else null,
                    km = km, freightCents = fc, status = status, receivedCents = rc,
                    receivedDay = if (status == PaymentStatus.PENDING) null else (receivedDay ?: dep),
                    linkedTripId = linked, notes = notes.trim()
                )
                if (kmMode == KmMode.GPS && gpsKm != null) GpsTracker.reset(ctx)
                val goFuel = hadFuel
                val tollValues: List<Long> = if (hasToll) tollInput.values.map { it ?: 0L } else emptyList()
                vm.saveTrip(entity, tollValues) { newId ->
                    vm.toast("Viagem salva")
                    if (goFuel) onSavedWithFuel(newId) else onBack()
                }
            })
            Spacer(Modifier.height(24.dp))
        }
    }
}

@Composable
fun LoadingOrMissing(loaded: Boolean, onBack: () -> Unit) {
    ScreenScaffold("", onBack = onBack) { pad ->
        Column(Modifier.padding(pad).padding(24.dp)) {
            Text(if (loaded) "Registro não encontrado (pode ter sido excluído)." else "Carregando…")
        }
    }
}

// =====================================================================
// Detalhe da viagem
// =====================================================================

@Composable
fun TripDetailScreen(
    vm: AppViewModel, id: Long, onBack: () -> Unit, onEdit: () -> Unit, onAddFuel: () -> Unit, onAddExpense: () -> Unit,
    onOpenFuel: (Long) -> Unit, onOpenExpense: (Long) -> Unit, onRegisterReturn: () -> Unit, onOpenTrip: (Long) -> Unit
) {
    val data by vm.data.collectAsStateWithLifecycle()
    val t = data.trip(id)
    if (t == null) { LoadingOrMissing(data.loaded, onBack); return }
    val ext = LocalExtra.current
    val r = FinanceCalculator.tripResult(t.toRec(), data.ledger)
    val fuels = data.fuelings.filter { it.tripId == t.id }
    val exps = data.expenses.filter { it.tripId == t.id }
    val other = data.trip(t.linkedTripId)

    ScreenScaffold(
        title = t.route,
        onBack = onBack,
        actions = {
            IconButton(onClick = onEdit) { Icon(Icons.Default.Edit, "Editar") }
            DeleteAction("esta viagem") { vm.deleteTrip(t); onBack() }
        }
    ) { pad ->
        FormColumn(pad) {
            RCard {
                Text(data.truck(t.truckId)?.label ?: "", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text(Formats.date(t.departureDay) + (t.arrivalDay?.let { " até " + Formats.date(it) } ?: ""), style = MaterialTheme.typography.bodyMedium)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(top = 6.dp)) {
                    Badge(if (t.loaded) "Carregado" else "Vazio", MaterialTheme.colorScheme.primary)
                    Badge(t.status.label, statusColor(t.status))
                    Badge("Km: " + t.kmMode.label, MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            RCard {
                KeyValue("Frete contratado", Formats.money(r.freightCents))
                KeyValue("Recebido", Formats.money(r.receivedCents), ext.positive)
                if (r.receivedCents < r.freightCents) KeyValue("A receber", Formats.money(r.freightCents - r.receivedCents), ext.warning)
                KeyValue("Quilômetros", Formats.km(r.km))
                if (t.kmMode == KmMode.ODOMETER && t.odoStart != null && t.odoEnd != null)
                    KeyValue("Hodômetro", Formats.decimal(t.odoStart) + " → " + Formats.decimal(t.odoEnd))
                if (t.gpsKm != null) KeyValue("Estimativa do GPS", Formats.km(t.gpsKm))
                KeyValue("Valor por km", r.perKmCents?.let { Formats.money(it) } ?: "—")
                KeyValue("Combustível da viagem", Formats.money(r.fuelCents), ext.negative)
                val tripTolls = data.tollsOf(t.id)
                if (tripTolls.isNotEmpty()) {
                    KeyValue("Pedágios (" + tripTolls.size + ")", Formats.money(r.tollCents), ext.negative)
                    tripTolls.forEach { tl ->
                        Text("   Pedágio " + tl.position + ": " + Formats.money(tl.amountCents), style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
                KeyValue("Outras despesas da viagem", Formats.money(r.costsCents - r.fuelCents - r.tollCents), ext.negative)
                HorizontalDivider(Modifier.padding(vertical = 6.dp))
                KeyValue("Resultado da viagem", Formats.money(r.resultCents), if (r.resultCents >= 0) ext.positive else ext.negative, bold = true)
            }

            SectionTitle("Ida e volta")
            if (other != null) {
                val ro = FinanceCalculator.tripResult(other.toRec(), data.ledger)
                RCard(onClick = { onOpenTrip(other.id) }) {
                    Text("Trecho ligado: " + other.route, style = MaterialTheme.typography.titleSmall)
                    Text(Formats.date(other.departureDay) + " · " + Formats.km(other.km) + " · " + Formats.money(other.freightCents),
                        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    HorizontalDivider(Modifier.padding(vertical = 6.dp))
                    KeyValue("Operação completa (ida + volta)", Formats.money(r.resultCents + ro.resultCents),
                        if (r.resultCents + ro.resultCents >= 0) ext.positive else ext.negative, bold = true)
                    val totalKm = r.km + ro.km
                    KeyValue("Frete médio por km da operação", FinanceCalculator.valuePerKmCents(r.freightCents + ro.freightCents, totalKm)?.let { Formats.money(it) } ?: "—")
                }
            } else {
                OutlinedButton(onClick = onRegisterReturn, modifier = Modifier.fillMaxWidth()) {
                    Icon(Icons.Default.SwapHoriz, null); Spacer(Modifier.width(8.dp)); Text("Cadastrar a volta deste trecho")
                }
            }

            SectionTitle("Abastecimentos da viagem", trailing = { TextButton(onClick = onAddFuel) { Text("+ Adicionar") } })
            if (fuels.isEmpty()) Text("Nenhum abastecimento ligado a esta viagem.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            fuels.forEach { f -> FuelCard(f, data) { onOpenFuel(f.id) } }

            SectionTitle("Despesas da viagem", trailing = { TextButton(onClick = onAddExpense) { Text("+ Adicionar") } })
            if (exps.isEmpty()) Text("Pedágios, alimentação e outras despesas desta viagem.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            exps.forEach { e ->
                RCard(onClick = { onOpenExpense(e.id) }) {
                    Row {
                        Text(e.category.label + (if (e.description.isNotBlank()) " · " + e.description else ""), modifier = Modifier.weight(1f))
                        Text(Formats.money(e.amountCents), color = ext.negative, fontWeight = FontWeight.SemiBold)
                    }
                    if (e.personal) Text("Pessoal (não entra no custo)", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            if (t.notes.isNotBlank()) { SectionTitle("Observações"); Text(t.notes) }
            Spacer(Modifier.height(24.dp))
        }
    }
}

// =====================================================================
// Abastecimento
// =====================================================================

@Composable
fun FuelFormScreen(vm: AppViewModel, id: Long, tripId: Long, onBack: () -> Unit) {
    val data by vm.data.collectAsStateWithLifecycle()
    val settings by vm.settings.collectAsStateWithLifecycle()
    val existing = data.fuelings.firstOrNull { it.id == id }
    if (id > 0 && existing == null) { LoadingOrMissing(data.loaded, onBack); return }
    val trip0 = data.trip(existing?.tripId ?: tripId.takeIf { it > 0 })

    var truckId by remember { mutableStateOf(existing?.truckId ?: trip0?.truckId ?: settings.lastTruckId?.takeIf { l -> data.trucks.any { it.id == l } } ?: data.trucks.firstOrNull()?.id) }
    var linkTrip by remember { mutableStateOf(existing?.tripId ?: trip0?.id) }
    var day by remember { mutableStateOf<Long?>(existing?.day ?: trip0?.departureDay ?: LocalDate.now().toEpochDay()) }
    var station by remember { mutableStateOf(existing?.station ?: "") }
    var odo by remember { mutableStateOf(existing?.odometer?.let { Formats.decimal(it) } ?: "") }
    var liters by remember { mutableStateOf(existing?.liters?.let { Formats.decimal(it, 3) } ?: "") }
    var price by remember { mutableStateOf(existing?.pricePerLiterCents?.let { Formats.moneyInput(it) } ?: "") }
    var total by remember { mutableStateOf(existing?.totalCents?.let { Formats.moneyInput(it) } ?: "") }
    var fuelType by remember { mutableStateOf(existing?.fuelType ?: "Diesel S10") }
    var fullTank by remember { mutableStateOf(existing?.fullTank ?: true) }
    var method by remember { mutableStateOf(existing?.paymentMethod ?: PaymentMethod.FUEL_CARD) }
    var notes by remember { mutableStateOf(existing?.notes ?: "") }
    var showErrors by remember { mutableStateOf(false) }

    val l = Formats.parseDecimal(liters)
    val p = Formats.parseMoney(price)
    val tt = Formats.parseMoney(total)
    // Total: usa o informado; se vazio, calcula litros x preço. Preço: se vazio, calcula total ÷ litros.
    val totalCents: Long? = tt ?: if (l != null && p != null) FuelCalculator.totalCents(l, p) else null
    val priceCents: Long? = p ?: if (l != null && totalCents != null) FuelCalculator.pricePerLiterCents(totalCents, l) else null

    val errLiters = if (l == null || l <= 0.0) "Informe os litros" else null
    val errTotal = if (totalCents == null || totalCents <= 0L) "Informe o preço por litro ou o valor total" else null
    val errTruck = if (truckId == null) "Escolha o caminhão" else null
    val valid = errLiters == null && errTotal == null && errTruck == null && day != null

    ScreenScaffold(
        title = if (existing != null) "Editar abastecimento" else "Abastecimento",
        onBack = onBack,
        actions = { if (existing != null) DeleteAction("este abastecimento") { vm.deleteFueling(existing); onBack() } }
    ) { pad ->
        FormColumn(pad) {
            Dropdown("Caminhão", data.trucks, data.truck(truckId), { it.label }, { truckId = it.id; linkTrip = null }, error = if (showErrors) errTruck else null)
            val tripOptions = data.trips.filter { it.truckId == truckId }.take(30)
            Dropdown<TripEntity?>(
                "Viagem (opcional)", listOf<TripEntity?>(null) + tripOptions, data.trip(linkTrip),
                { it?.let { t -> Formats.date(t.departureDay) + " · " + t.route } ?: "Abastecimento avulso" }, { linkTrip = it?.id },
                placeholder = "Abastecimento avulso"
            )
            Text("O abastecimento é registrado uma única vez. Ligado a uma viagem, ele entra no resultado da viagem e no total do mês, sem duplicar.",
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            DateField("Data", day, { day = it })
            Field("Posto", station, { station = it })
            NumberField("Hodômetro do caminhão", odo, { odo = it }, suffix = "km",
                supporting = data.truck(truckId)?.currentKm?.let { "Última km registrada: " + Formats.decimal(it) })
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                NumberField("Litros", liters, { liters = it }, Modifier.weight(1f), suffix = "L", error = if (showErrors) errLiters else null)
                MoneyField("Preço/litro", price, { price = it }, Modifier.weight(1f))
            }
            MoneyField("Valor total", total, { total = it }, error = if (showErrors) errTotal else null,
                supporting = if (tt == null && totalCents != null) "Calculado: " + Formats.money(totalCents) else null)
            if (priceCents != null) Text("Valor por litro: " + Formats.money(priceCents), style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary)
            ChoiceChips(listOf("Diesel S10", "Diesel S500", "Arla 32", "Outro"), fuelType, { it }, { fuelType = it })
            SwitchRow("Tanque cheio", fullTank, { fullTank = it }, "Necessário para calcular a média km/L com precisão")
            Dropdown("Forma de pagamento", PaymentMethod.entries.toList(), method, { it.label }, { method = it })
            Field("Observações", notes, { notes = it }, singleLine = false)
            PrimaryButton("Salvar abastecimento", icon = Icons.Default.Save, onClick = {
                showErrors = true
                val tId = truckId; val d = day
                if (!valid || tId == null || d == null || l == null || totalCents == null) return@PrimaryButton
                vm.saveFueling(
                    FuelingEntity(
                        id = existing?.id ?: 0L, truckId = tId, tripId = linkTrip, day = d, station = station.trim(),
                        odometer = Formats.parseDecimal(odo), liters = l, pricePerLiterCents = priceCents ?: 0L,
                        totalCents = totalCents, fuelType = fuelType, fullTank = fullTank, paymentMethod = method, notes = notes.trim()
                    )
                ) { vm.toast("Abastecimento salvo"); onBack() }
            })
            Spacer(Modifier.height(24.dp))
        }
    }
}
