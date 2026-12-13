package br.com.rotadagestao.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.LocalDate
import java.time.YearMonth

class FuelAndFormatsTest {

    private fun d(day: Int, month: Int = 1) = LocalDate.of(2027, month, day).toEpochDay()
    private fun f(id: Long, day: Long, odo: Double?, liters: Double, full: Boolean, truck: Long = 1) =
        FuelRec(id, truck, null, day, odo, liters, 0, full)

    @Test
    fun mediaTanqueCheioATanqueCheio() {
        val fuels = listOf(
            f(1, d(1), 100_000.0, 300.0, true),
            f(2, d(3), 100_500.0, 100.0, false), // parcial no meio
            f(3, d(5), 101_200.0, 300.0, true)   // 1.200 km com 400 L
        )
        val c = FuelCalculator.consumption(fuels, null)!!
        assertEquals(1200.0, c.km, 0.001)
        assertEquals(400.0, c.liters, 0.001)
        assertEquals(3.0, c.kmPerLiter, 0.0001)
    }

    @Test
    fun semDadosSuficientesNaoMostraMedia() {
        assertNull(FuelCalculator.consumption(emptyList(), null))
        assertNull(FuelCalculator.consumption(listOf(f(1, d(1), 100_000.0, 300.0, true)), null))
        assertNull(FuelCalculator.consumption(listOf(f(1, d(1), null, 300.0, true), f(2, d(2), null, 300.0, true)), null))
        // sem tanque cheio
        assertNull(FuelCalculator.consumption(listOf(f(1, d(1), 100_000.0, 300.0, false), f(2, d(2), 100_800.0, 300.0, false)), null))
    }

    @Test
    fun mediaSeparadaPorCaminhao() {
        val fuels = listOf(
            f(1, d(1), 100_000.0, 300.0, true, truck = 1),
            f(2, d(1), 50_000.0, 300.0, true, truck = 2),
            f(3, d(5), 100_900.0, 300.0, true, truck = 1), // 900 km / 300 L
            f(4, d(5), 50_600.0, 300.0, true, truck = 2)   // 600 km / 300 L
        )
        val c = FuelCalculator.consumption(fuels, null)!!
        assertEquals(1500.0, c.km, 0.001)
        assertEquals(600.0, c.liters, 0.001)
    }

    @Test
    fun mediaSoNoPeriodo() {
        val fuels = listOf(
            f(1, d(20, 1), 100_000.0, 300.0, true),
            f(2, d(5, 2), 100_900.0, 300.0, true)
        )
        assertNull(FuelCalculator.consumption(fuels, DayRange.of(YearMonth.of(2027, 1))))
        assertEquals(3.0, FuelCalculator.consumption(fuels, DayRange.of(YearMonth.of(2027, 2)))!!.kmPerLiter, 0.0001)
    }

    @Test
    fun precoPorLitroETotal() {
        assertEquals(599L, FuelCalculator.pricePerLiterCents(179_700, 300.0))
        assertEquals(179_700L, FuelCalculator.totalCents(300.0, 599))
    }

    @Test
    fun formatacaoMonetaria() {
        assertEquals("R$ 1.234,56", Formats.money(123_456))
        assertEquals("R$ 0,05", Formats.money(5))
        assertEquals("-R$ 12.300,00", Formats.money(-1_230_000))
        assertEquals("R$ 1.000.000,00", Formats.money(100_000_000))
    }

    @Test
    fun leituraMonetaria() {
        assertEquals(250_000L, Formats.parseMoney("2.500"))
        assertEquals(250_000L, Formats.parseMoney("2500"))
        assertEquals(250_050L, Formats.parseMoney("2.500,50"))
        assertEquals(250_050L, Formats.parseMoney("R$ 2.500,50"))
        assertEquals(250_050L, Formats.parseMoney("2500.5"))
        assertEquals(599L, Formats.parseMoney("5,99"))
        assertNull(Formats.parseMoney(""))
        assertNull(Formats.parseMoney("abc"))
        assertNull(Formats.parseMoney("-10"))
    }

    @Test
    fun leituraDecimalEDatas() {
        assertEquals(150.5, Formats.parseDecimal("150,5")!!, 0.0001)
        assertEquals(150.5, Formats.parseDecimal("150.5")!!, 0.0001)
        assertEquals(120330.0, Formats.parseDecimal("120.330")!!, 0.0001)
        assertEquals("13/12/2026", Formats.date(LocalDate.of(2026, 12, 13).toEpochDay()))
        assertEquals(LocalDate.of(2026, 12, 13).toEpochDay(), Formats.parseDate("13/12/2026"))
        assertNull(Formats.parseDate("31/02/2026"))
        assertEquals("1.234,5", Formats.decimal(1234.5))
        assertEquals("330", Formats.decimal(330.0))
    }

    @Test
    fun recorrenciasSemDuplicar() {
        val r = RecurringRec(1, 31, LocalDate.of(2027, 1, 10).toEpochDay(), null, true)
        val today = LocalDate.of(2027, 3, 15)
        val all = RecurrenceCalculator.pending(listOf(r), emptySet(), today)
        // jan/31 e fev/28 (último dia). Março (31) ainda não chegou.
        assertEquals(listOf("2027-01", "2027-02"), all.map { it.periodKey })
        assertEquals(LocalDate.of(2027, 2, 28).toEpochDay(), all[1].day)
        val again = RecurrenceCalculator.pending(listOf(r), setOf("1|2027-01", "1|2027-02"), today)
        assertEquals(0, again.size)
        val inactive = RecurrenceCalculator.pending(listOf(r.copy(active = false)), emptySet(), today)
        assertEquals(0, inactive.size)
    }
}
