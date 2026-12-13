package br.com.rotadagestao.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.YearMonth

class FinanceCalculatorTest {

    private val jan = DayRange.of(YearMonth.of(2027, 1))
    private fun d(day: Int, month: Int = 1, year: Int = 2027) = LocalDate.of(year, month, day).toEpochDay()

    private fun trip(
        id: Long, truck: Long = 1, day: Long = d(10), km: Double = 330.0, freight: Long = 250_000,
        status: PaymentStatus = PaymentStatus.RECEIVED, received: Long = 0, receivedDay: Long? = null, loaded: Boolean = true
    ) = TripRec(id, truck, day, km, freight, received, receivedDay, status, loaded)

    private fun exp(id: Long, cat: ExpenseCategory, cents: Long, truck: Long? = 1, trip: Long? = null, day: Long = d(15), personal: Boolean = false) =
        ExpenseRec(id, truck, trip, day, cat, cents, personal)

    @Test
    fun exemploDoDocumento_resultadoOperacional12300() {
        val ledger = Ledger(
            trips = listOf(trip(1, freight = 1_850_000)),
            fuels = listOf(FuelRec(1, 1, null, d(12), null, 500.0, 350_000, false)),
            expenses = listOf(exp(1, ExpenseCategory.TOLL, 70_000), exp(2, ExpenseCategory.WASH, 50_000)),
            maintenances = listOf(MaintRec(1, 1, d(20), 150_000))
        )
        val s = FinanceCalculator.summarize(ledger, jan)
        assertEquals(1_850_000, s.grossCents)
        assertEquals(1_850_000, s.receivedCents)
        assertEquals(350_000, s.fuelCents)
        assertEquals(70_000, s.tollCents)
        assertEquals(150_000, s.maintenanceCents)
        assertEquals(50_000, s.otherCents)
        assertEquals(1_230_000, s.cashResultCents)
        assertEquals(1_230_000, s.contractedResultCents)
    }

    @Test
    fun fretePendenteNaoEntraComoDinheiroRecebido() {
        val ledger = Ledger(
            trips = listOf(
                trip(1, freight = 250_000, status = PaymentStatus.PENDING),
                trip(2, freight = 100_000, status = PaymentStatus.PARTIAL, received = 40_000, receivedDay = d(20))
            ),
            expenses = listOf(exp(1, ExpenseCategory.TOLL, 10_000))
        )
        val s = FinanceCalculator.summarize(ledger, jan)
        assertEquals(350_000, s.grossCents)
        assertEquals(40_000, s.receivedCents)
        assertEquals(310_000, s.pendingCents)
        assertEquals(30_000, s.cashResultCents)        // 40.000 - 10.000
        assertEquals(340_000, s.contractedResultCents) // 350.000 - 10.000
    }

    @Test
    fun recebimentoContaNoMesEmQueODinheiroEntrou() {
        val ledger = Ledger(trips = listOf(trip(1, day = d(28), freight = 200_000, receivedDay = d(5, 2))))
        assertEquals(200_000, FinanceCalculator.summarize(ledger, jan).grossCents)
        assertEquals(0, FinanceCalculator.summarize(ledger, jan).receivedCents)
        assertEquals(200_000, FinanceCalculator.summarize(ledger, DayRange.of(YearMonth.of(2027, 2))).receivedCents)
    }

    @Test
    fun caminhoesNaoSeMisturam() {
        val ledger = Ledger(
            trips = listOf(trip(1, truck = 1, freight = 100_000), trip(2, truck = 2, freight = 300_000)),
            expenses = listOf(
                exp(1, ExpenseCategory.TOLL, 5_000, truck = 1),
                exp(2, ExpenseCategory.TOLL, 7_000, truck = 2),
                exp(3, ExpenseCategory.DOCUMENTS, 9_000, truck = null)
            )
        )
        val t1 = FinanceCalculator.summarize(ledger, jan, 1)
        val t2 = FinanceCalculator.summarize(ledger, jan, 2)
        val fleet = FinanceCalculator.summarize(ledger, jan, null)
        assertEquals(100_000, t1.grossCents); assertEquals(5_000, t1.totalCostsCents)
        assertEquals(300_000, t2.grossCents); assertEquals(7_000, t2.totalCostsCents)
        assertEquals(400_000, fleet.grossCents); assertEquals(21_000, fleet.totalCostsCents)
    }

    @Test
    fun despesaPessoalFicaSeparada() {
        val ledger = Ledger(
            trips = listOf(trip(1, freight = 100_000)),
            expenses = listOf(exp(1, ExpenseCategory.FOOD, 3_000, personal = true), exp(2, ExpenseCategory.FOOD, 2_000))
        )
        val s = FinanceCalculator.summarize(ledger, jan)
        assertEquals(2_000, s.totalCostsCents)
        assertEquals(3_000, s.personalCents)
        assertEquals(98_000, s.cashResultCents)
    }

    @Test
    fun idaEVoltaSeparadas_vazioEcarregado() {
        val ledger = Ledger(
            trips = listOf(
                trip(1, km = 330.0, freight = 250_000, loaded = true),
                trip(2, km = 330.0, freight = 0, loaded = false)
            )
        )
        val s = FinanceCalculator.summarize(ledger, jan)
        assertEquals(2, s.tripCount)
        assertEquals(660.0, s.km, 0.001)
        assertEquals(330.0, s.loadedKm, 0.001)
        assertEquals(330.0, s.emptyKm, 0.001)
        assertEquals(Math.round(250_000 / 660.0), s.revenuePerKmCents)
    }

    @Test
    fun resultadoDaViagemEValorPorKm() {
        val t = trip(7, km = 330.0, freight = 250_000)
        val ledger = Ledger(
            trips = listOf(t),
            fuels = listOf(FuelRec(1, 1, 7, d(10), null, 100.0, 60_000, false), FuelRec(2, 1, null, d(10), null, 50.0, 30_000, false)),
            expenses = listOf(exp(1, ExpenseCategory.TOLL, 12_000, trip = 7), exp(2, ExpenseCategory.FOOD, 4_000, trip = 7, personal = true))
        )
        val r = FinanceCalculator.tripResult(t, ledger)
        assertEquals(72_000, r.costsCents)
        assertEquals(178_000, r.resultCents)
        assertEquals(758L, r.perKmCents) // R$ 7,58/km
    }

    @Test
    fun divisaoPorZeroProtegida() {
        assertNull(FinanceCalculator.valuePerKmCents(100_000, 0.0))
        assertNull(FinancialSummary(grossCents = 100).revenuePerKmCents)
        assertNull(FuelCalculator.pricePerLiterCents(1000, 0.0))
    }

    @Test
    fun hodometro() {
        assertEquals(330.0, FinanceCalculator.odometerDistance(120_000.0, 120_330.0)!!, 0.001)
        assertNull(FinanceCalculator.odometerDistance(120_330.0, 120_000.0))
        assertNull(FinanceCalculator.odometerDistance(null, 120_000.0))
    }

    @Test
    fun abastecimentoDeViagemNaoDuplica() {
        // O abastecimento existe UMA vez (vinculado à viagem) e entra uma única vez no total do mês.
        val ledger = Ledger(
            trips = listOf(trip(1)),
            fuels = listOf(FuelRec(1, 1, 1, d(10), null, 100.0, 60_000, false))
        )
        assertEquals(60_000, FinanceCalculator.summarize(ledger, jan).fuelCents)
    }

    @Test
    fun serieMensal() {
        val ledger = Ledger(trips = listOf(trip(1, day = d(10, 1)), trip(2, day = d(10, 3))))
        val series = FinanceCalculator.monthlySeries(ledger, YearMonth.of(2027, 3), 3, null)
        assertEquals(listOf(YearMonth.of(2027, 1), YearMonth.of(2027, 2), YearMonth.of(2027, 3)), series.map { it.first })
        assertEquals(listOf(250_000L, 0L, 250_000L), series.map { it.second.grossCents })
        assertTrue(series[1].second.tripCount == 0)
    }
}
