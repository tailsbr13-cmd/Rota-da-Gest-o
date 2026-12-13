package br.com.rotadagestao.domain

import java.time.YearMonth

/**
 * Resumo financeiro de um período.
 *
 * - grossCents: fretes CONTRATADOS (viagens com saída no período).
 * - receivedCents: dinheiro EFETIVAMENTE recebido no período (pela data de recebimento).
 * - pendingCents: parte ainda não recebida dos fretes contratados no período.
 * - cashResultCents (resultado operacional): recebido - custos do período.
 * - contractedResultCents: contratado - custos do período (visão da operação).
 * Despesas pessoais NÃO entram nos custos; ficam em personalCents.
 */
data class FinancialSummary(
    val grossCents: Long = 0,
    val receivedCents: Long = 0,
    val pendingCents: Long = 0,
    val fuelCents: Long = 0,
    val tollCents: Long = 0,
    val maintenanceCents: Long = 0,
    val otherDirectCents: Long = 0,
    val otherOperationalCents: Long = 0,
    val personalCents: Long = 0,
    val km: Double = 0.0,
    val loadedKm: Double = 0.0,
    val emptyKm: Double = 0.0,
    val tripCount: Int = 0,
    val liters: Double = 0.0,
    val avgKmPerLiter: Double? = null
) {
    /** Combustível + pedágios + alimentação/hospedagem. */
    val directCostsCents: Long get() = fuelCents + tollCents + otherDirectCents
    /** Manutenção + documentação, seguros e demais. */
    val operationalCostsCents: Long get() = maintenanceCents + otherOperationalCents
    val totalCostsCents: Long get() = directCostsCents + operationalCostsCents
    /** "Outras despesas" do dashboard: tudo que não é combustível, pedágio ou manutenção. */
    val otherCents: Long get() = otherDirectCents + otherOperationalCents
    val cashResultCents: Long get() = receivedCents - totalCostsCents
    val contractedResultCents: Long get() = grossCents - totalCostsCents

    /** Frete por km (contratado). null se não houver km. */
    val revenuePerKmCents: Long? get() = if (km > 0.0) Math.round(grossCents / km) else null
    /** Custo de combustível por km. null se não houver km. */
    val fuelCostPerKmCents: Long? get() = if (km > 0.0) Math.round(fuelCents / km) else null
    val costPerKmCents: Long? get() = if (km > 0.0) Math.round(totalCostsCents / km) else null

    fun byGroup(): Map<CostGroup, Long> = linkedMapOf(
        CostGroup.FUEL to fuelCents,
        CostGroup.TOLL to tollCents,
        CostGroup.MAINTENANCE to maintenanceCents,
        CostGroup.OTHER_DIRECT to otherDirectCents,
        CostGroup.OPERATIONAL to otherOperationalCents
    )
}

data class TripResult(
    val freightCents: Long,
    val receivedCents: Long,
    val costsCents: Long,
    val fuelCents: Long,
    val km: Double,
    val tollCents: Long = 0
) {
    val resultCents: Long get() = freightCents - costsCents
    val perKmCents: Long? get() = if (km > 0.0) Math.round(freightCents / km) else null
}

object FinanceCalculator {

    /** Valor efetivamente recebido de uma viagem (limitado ao frete, nunca negativo). */
    fun receivedOf(t: TripRec): Long = when (t.status) {
        PaymentStatus.RECEIVED -> t.freightCents
        PaymentStatus.PENDING -> 0L
        PaymentStatus.PARTIAL -> t.receivedCents.coerceIn(0L, t.freightCents)
    }

    /** Dia em que o dinheiro entrou (se não informado, usa a data de saída). */
    private fun receivedDayOf(t: TripRec): Long = t.receivedDay ?: t.departureDay

    /**
     * @param truckId null = toda a frota (consolidado). Quando informado, só entram registros
     * daquele caminhão — despesas sem caminhão NÃO entram em relatórios individuais.
     */
    fun summarize(ledger: Ledger, range: DayRange, truckId: Long? = null): FinancialSummary {
        fun matches(id: Long?): Boolean = truckId == null || id == truckId

        val trips = ledger.trips.filter { matches(it.truckId) }
        val periodTrips = trips.filter { it.departureDay in range }

        val gross = periodTrips.sumOf { it.freightCents }
        val pending = periodTrips.sumOf { (it.freightCents - receivedOf(it)).coerceAtLeast(0L) }
        val received = trips.filter { receivedOf(it) > 0 && receivedDayOf(it) in range }.sumOf { receivedOf(it) }

        val fuels = ledger.fuels.filter { matches(it.truckId) && it.day in range }
        var fuel = fuels.sumOf { it.totalCents }
        // Pedágios lançados dentro da viagem (registros individuais) entram uma única vez, aqui.
        var toll = ledger.tolls.filter { matches(it.truckId) && it.day in range }.sumOf { it.amountCents }
        var maint = ledger.maintenances.filter { matches(it.truckId) && it.day in range }.sumOf { it.amountCents }
        var otherDirect = 0L
        var otherOper = 0L
        var personal = 0L

        for (e in ledger.expenses) {
            if (e.day !in range) continue
            if (e.personal) {
                if (truckId == null || e.truckId == truckId) personal += e.amountCents
                continue
            }
            if (!matches(e.truckId)) continue
            when (e.category.group) {
                CostGroup.FUEL -> fuel += e.amountCents
                CostGroup.TOLL -> toll += e.amountCents
                CostGroup.MAINTENANCE -> maint += e.amountCents
                CostGroup.OTHER_DIRECT -> otherDirect += e.amountCents
                CostGroup.OPERATIONAL -> otherOper += e.amountCents
            }
        }

        val km = periodTrips.sumOf { it.km }
        val loadedKm = periodTrips.filter { it.loaded }.sumOf { it.km }

        val consumption = FuelCalculator.consumption(ledger.fuels.filter { matches(it.truckId) }, range)

        return FinancialSummary(
            grossCents = gross,
            receivedCents = received,
            pendingCents = pending,
            fuelCents = fuel,
            tollCents = toll,
            maintenanceCents = maint,
            otherDirectCents = otherDirect,
            otherOperationalCents = otherOper,
            personalCents = personal,
            km = km,
            loadedKm = loadedKm,
            emptyKm = km - loadedKm,
            tripCount = periodTrips.size,
            liters = fuels.sumOf { it.liters },
            avgKmPerLiter = consumption?.kmPerLiter
        )
    }

    /** Resultado de uma viagem: frete - (abastecimentos e despesas vinculados a ela, exceto pessoais). */
    fun tripResult(trip: TripRec, ledger: Ledger): TripResult {
        val fuel = ledger.fuels.filter { it.tripId == trip.id }.sumOf { it.totalCents }
        val exp = ledger.expenses.filter { it.tripId == trip.id && !it.personal }.sumOf { it.amountCents }
        val tolls = ledger.tolls.filter { it.tripId == trip.id }.sumOf { it.amountCents }
        return TripResult(
            freightCents = trip.freightCents,
            receivedCents = receivedOf(trip),
            costsCents = fuel + exp + tolls,
            fuelCents = fuel,
            km = trip.km,
            tollCents = tolls
        )
    }

    /** Últimos [count] meses terminando em [last] (inclusive), do mais antigo ao mais recente. */
    fun monthlySeries(ledger: Ledger, last: YearMonth, count: Int, truckId: Long?): List<Pair<YearMonth, FinancialSummary>> =
        (count - 1 downTo 0).map { back ->
            val ym = last.minusMonths(back.toLong())
            ym to summarize(ledger, DayRange.of(ym), truckId)
        }

    /** Valor por km = frete ÷ km. Retorna null quando km é zero (evita divisão por zero). */
    fun valuePerKmCents(freightCents: Long, km: Double): Long? = if (km > 0.0) Math.round(freightCents / km) else null

    /** Hodômetro: km final - km inicial. null se inválido (final menor que inicial). */
    fun odometerDistance(start: Double?, end: Double?): Double? {
        if (start == null || end == null) return null
        val d = end - start
        return if (d < 0) null else d
    }
}
