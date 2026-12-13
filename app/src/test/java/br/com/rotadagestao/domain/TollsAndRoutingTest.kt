package br.com.rotadagestao.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.YearMonth

class TollsAndRoutingTest {

    private val jan = DayRange.of(YearMonth.of(2027, 1))
    private val d10 = LocalDate.of(2027, 1, 10).toEpochDay()

    // ------------------------------ Pedágios ------------------------------

    @Test
    fun somaDoExemplo_85_50() {
        val t = Tolls.read(listOf("25,50", "30,00", "30"))
        assertTrue(t.isValid)
        assertEquals(8_550L, t.totalCents)
    }

    @Test
    fun totalEmTempoRealIgnoraCamposAindaVazios() {
        val t = Tolls.read(listOf("25,50", "", "abc"))
        assertEquals(2_550L, t.totalCents)
        assertEquals(listOf(1, 2), t.invalid)
        assertFalse(t.isValid)
    }

    @Test
    fun naoAceitaNegativo() {
        assertFalse(Tolls.read(listOf("-5")).isValid)
    }

    @Test
    fun ajustarQuantidadePreservaValores() {
        assertEquals(listOf("10", "20", "", ""), Tolls.resize(listOf("10", "20"), 4))
        assertEquals(listOf("10"), Tolls.resize(listOf("10", "20", ""), 1))
        assertEquals(1, Tolls.filledLost(listOf("10", "20", ""), 1))
        assertEquals(0, Tolls.filledLost(listOf("10", "", ""), 1))
    }

    @Test
    fun pedagiosEntramNosRelatoriosENoResultadoDaViagemSemDuplicar() {
        val trip = TripRec(1, 1, d10, 330.0, 250_000, 0, null, PaymentStatus.RECEIVED, true)
        val ledger = Ledger(
            trips = listOf(trip, TripRec(2, 2, d10, 100.0, 50_000, 0, null, PaymentStatus.RECEIVED, true)),
            tolls = listOf(
                TollRec(1, 1, 1, d10, 2_550), TollRec(2, 1, 1, d10, 3_000), TollRec(3, 1, 1, d10, 3_000),
                TollRec(4, 2, 2, d10, 1_000)
            )
        )
        val fleet = FinanceCalculator.summarize(ledger, jan)
        assertEquals(9_550L, fleet.tollCents)
        assertEquals(300_000L - 9_550L, fleet.cashResultCents)
        assertEquals(8_550L, FinanceCalculator.summarize(ledger, jan, 1).tollCents) // só o caminhão 1
        val r = FinanceCalculator.tripResult(trip, ledger)
        assertEquals(8_550L, r.tollCents)
        assertEquals(250_000L - 8_550L, r.resultCents)
    }

    @Test
    fun viagemSemPedagio() {
        val trip = TripRec(1, 1, d10, 330.0, 250_000, 0, null, PaymentStatus.RECEIVED, true)
        val s = FinanceCalculator.summarize(Ledger(trips = listOf(trip)), jan)
        assertEquals(0L, s.tollCents)
        assertEquals(250_000L, s.cashResultCents)
    }

    // ------------------------------ Rotas ------------------------------

    private val sp = City(3550308, "São Paulo", "SP", -23.5329, -46.6395, 11_895_578)
    private val rp = City(3543402, "Ribeirão Preto", "SP", -21.1699, -47.8099, 731_639)

    @Test
    fun leRespostaOsrm() {
        val body = """{"code":"Ok","routes":[{"legs":[{"steps":[],"summary":"","weight":15000.1,"duration":11821.4,"distance":316842.7}],
            "weight_name":"routability","weight":15000.1,"duration":11821.4,"distance":316842.7}],"waypoints":[]}"""
        val out = RouteParsing.parseOsrm(200, body)
        assertTrue(out is RouteOutcome.Success)
        val r = (out as RouteOutcome.Success).result
        assertEquals(316.8, r.km, 0.001)
        assertEquals("3 h 17 min", r.durationText)
    }

    @Test
    fun errosDoServicoViramMensagensClaras() {
        assertEquals(RouteError.BUSY, (RouteParsing.parseOsrm(429, "") as RouteOutcome.Failure).error)
        assertEquals(RouteError.UNAVAILABLE, (RouteParsing.parseOsrm(503, null) as RouteOutcome.Failure).error)
        assertEquals(RouteError.NO_ROUTE, (RouteParsing.parseOsrm(200, """{"code":"NoRoute","message":"x"}""") as RouteOutcome.Failure).error)
        assertEquals(RouteError.INVALID_RESPONSE, (RouteParsing.parseOsrm(200, "<html>") as RouteOutcome.Failure).error)
        assertEquals(RouteError.INVALID_RESPONSE, (RouteParsing.parseOsrm(200, """{"code":"Ok","routes":[]}""") as RouteOutcome.Failure).error)
        assertTrue(RouteError.TIMEOUT.retryable)
        assertFalse(RouteError.NO_ROUTE.retryable)
    }

    @Test
    fun urlUsaLongitudeLatitudeComPonto() {
        val url = RouteParsing.osrmUrl("https://router.project-osrm.org/", sp, rp)
        assertEquals(
            "https://router.project-osrm.org/route/v1/driving/-46.63950,-23.53290;-47.80990,-21.16990?overview=false&alternatives=false&steps=false",
            url
        )
        assertEquals("3550308-3543402", RouteParsing.cacheKey(sp, rp))
    }

    @Test
    fun porcentagemSoPorEtapasReais() {
        assertEquals(listOf(0, 20, 40, 60, 80), RouteStage.entries.map { it.startPercent })
        assertEquals(100, RouteStage.DONE_PERCENT)
    }
}
