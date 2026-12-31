package br.com.rotadagestao

import android.app.Application
import android.graphics.Bitmap
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.hasScrollToNodeAction
import androidx.compose.ui.test.hasText
import androidx.activity.ComponentActivity
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.test.core.app.ApplicationProvider
import br.com.rotadagestao.data.ExpenseEntity
import br.com.rotadagestao.data.FuelingEntity
import br.com.rotadagestao.data.MaintenanceEntity
import br.com.rotadagestao.data.Repository
import br.com.rotadagestao.data.Settings
import br.com.rotadagestao.data.TripEntity
import br.com.rotadagestao.data.TruckEntity
import br.com.rotadagestao.domain.ExpenseCategory
import br.com.rotadagestao.domain.KmMode
import br.com.rotadagestao.domain.PaymentMethod
import br.com.rotadagestao.domain.PaymentStatus
import br.com.rotadagestao.ui.AppViewModel
import br.com.rotadagestao.ui.RotaApp
import kotlinx.coroutines.runBlocking
import org.junit.Assume.assumeTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File
import java.time.YearMonth

/**
 * Gera as capturas de tela da Google Play a partir das TELAS REAIS do app, com dados de exemplo.
 * 360x640 dp em xxhdpi = 1080 x 1920 px (proporção 9:16 exigida pela Play).
 *
 * Só roda quando pedido (-Drg.screenshots=true, ver workflow "Capturas da loja").
 * Saída: arquivos PNG na pasta app/build/store-screenshots
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(application = Application::class, sdk = [34], qualifiers = "w360dp-h640dp-port-xxhdpi")
class StoreScreenshotsTest {

    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private val out = File("build/store-screenshots").apply { mkdirs() }

    /** Avança o relógio das animações (gráficos animam por 0,7 s) e espera a tela assentar. */
    private fun settle(ms: Long = 2_500) {
        compose.mainClock.advanceTimeBy(ms)
        try {
            compose.waitForIdle()
        } catch (e: Throwable) {
            println("Aviso: a tela não ficou totalmente parada (${e.javaClass.simpleName}: ${e.message?.take(200)}). Seguindo com a captura.")
        }
    }

    private val log = StringBuilder()

    private fun report(name: String, e: Throwable) {
        log.appendLine("=== $name: ${e.javaClass.name}: ${e.message}")
        e.stackTrace.take(25).forEach { log.appendLine("    at $it") }
        var c = e.cause
        while (c != null) {
            log.appendLine("  Caused by ${c.javaClass.name}: ${c.message}")
            c.stackTrace.take(10).forEach { log.appendLine("    at $it") }
            c = c.cause
        }
        File(out, "diagnostico.txt").writeText(log.toString())
    }

    private fun shot(name: String) {
        settle()
        try {
            val bmp = compose.onRoot().captureToImage().asAndroidBitmap()
            File(out, "$name.png").outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
            log.appendLine("OK $name (${bmp.width}x${bmp.height})")
        } catch (e: Throwable) {
            report(name, e)
        }
        File(out, "diagnostico.txt").writeText(log.toString())
    }

    /** Executa um passo de navegação sem derrubar o teste inteiro. */
    private fun step(name: String, block: () -> Unit) {
        try { block() } catch (e: Throwable) { report(name, e) }
    }

    private fun scrollTo(text: String) {
        val scrollables = compose.onAllNodes(hasScrollToNodeAction())
        val n = scrollables.fetchSemanticsNodes().size
        for (i in 0 until n) {
            val ok = runCatching { scrollables[i].performScrollToNode(hasText(text)) }.isSuccess
            if (ok) return
        }
        error("Não encontrei '$text' para rolar a tela")
    }

    @Test
    fun gerarCapturasDaLoja() {
        assumeTrue("Capturas só são geradas quando pedido", System.getProperty("rg.screenshots") == "true")
        val app = ApplicationProvider.getApplicationContext<Application>()
        Settings.get(app).setAskedNotificationPermission() // não abre o pedido de permissão nas capturas
        val repo = Repository.get(app)
        val detailRoute = runBlocking { seed(repo) }

        val vm = AppViewModel(app)
        compose.mainClock.autoAdvance = false
        compose.setContent { RotaApp(vm) }
        var tries = 0
        while (vm.data.value.trips.size < 10 && tries++ < 200) {
            Thread.sleep(100)
            settle(100)
        }
        println("Dados carregados: ${vm.data.value.trips.size} viagens")

        // 1. Início: resultado do mês
        shot("01-inicio")

        // 2. Início: gráficos
        step("rolar-graficos") { scrollTo("EVOLUÇÃO MENSAL (ÚLTIMOS 6 MESES)") }
        shot("02-graficos")

        // 3. Viagens
        step("aba-viagens") { compose.onNodeWithContentDescription("Viagens").performClick() }
        shot("03-viagens")

        // 4. Detalhe da viagem (frete, km, pedágios, resultado)
        step("abrir-detalhe") { compose.onAllNodesWithText(detailRoute)[0].performClick() }
        shot("04-detalhe-da-viagem")
        step("voltar") { compose.runOnUiThread { compose.activity.onBackPressedDispatcher.onBackPressed() } }

        // 5. Abastecimentos e média km/L
        step("aba-abastecimentos") { compose.onNodeWithText("Abastecimentos").performClick() }
        shot("05-abastecimentos")

        // 6. Relatórios
        step("aba-relatorios") { compose.onNodeWithContentDescription("Relatórios").performClick() }
        shot("06-relatorios")

        // 7. Despesas
        step("aba-despesas") { compose.onNodeWithContentDescription("Despesas").performClick() }
        shot("07-despesas")
        File(out, "diagnostico.txt").writeText(log.toString())
    }

    /** Dados de exemplo (fictícios). Retorna a rota da viagem mostrada no detalhe. */
    private suspend fun seed(repo: Repository): String {
        val ym = YearMonth.now()
        fun d(day: Int, back: Long = 0) = ym.minusMonths(back).atDay(day.coerceAtMost(ym.minusMonths(back).lengthOfMonth())).toEpochDay()

        val t1 = repo.saveTruck(TruckEntity(name = "Cavalo 01", brand = "", model = "Carroceria aberta", year = 2020, plate = "RTA1G23",
            currentKm = 122_600.0, createdDay = d(1, 3)))
        val t2 = repo.saveTruck(TruckEntity(name = "Bitruck 02", brand = "", model = "Baú", year = 2018, plate = "GST4H56",
            currentKm = 287_400.0, createdDay = d(1, 3)))

        suspend fun trip(truck: Long, day: Int, back: Long, o: String, ou: String, de: String, du: String, km: Double, freight: Long,
                         status: PaymentStatus = PaymentStatus.RECEIVED, received: Long = 0, loaded: Boolean = true,
                         tolls: List<Long> = emptyList(), mode: KmMode = KmMode.MANUAL): Long =
            repo.saveTrip(
                TripEntity(truckId = truck, departureDay = d(day, back), arrivalDay = d(day + 1, back), origin = o, originUf = ou,
                    destination = de, destinationUf = du, loaded = loaded, kmMode = mode, km = km, freightCents = freight,
                    status = status, receivedCents = if (status == PaymentStatus.RECEIVED) freight else received,
                    receivedDay = if (status == PaymentStatus.PENDING) null else d(day + 2, back)),
                tolls
            )

        // Mês atual
        val ida = trip(t1, 2, 0, "São Paulo", "SP", "Ribeirão Preto", "SP", 316.0, 250_000, tolls = listOf(2_550, 3_000, 3_000))
        val volta = trip(t1, 4, 0, "Ribeirão Preto", "SP", "São Paulo", "SP", 316.0, 180_000, PaymentStatus.PARTIAL, received = 90_000,
            tolls = listOf(3_000, 3_000, 2_550))
        repo.saveTrip(repo.snapshot().trips.first { it.id == ida }.copy(linkedTripId = volta))
        trip(t1, 8, 0, "Campinas", "SP", "Curitiba", "PR", 520.0, 420_000, PaymentStatus.PENDING, tolls = listOf(4_610, 2_340, 3_980))
        trip(t1, 12, 0, "Curitiba", "PR", "Joinville", "SC", 130.0, 130_000, tolls = listOf(1_970))
        trip(t2, 3, 0, "Uberlândia", "MG", "Goiânia", "GO", 345.0, 310_000, tolls = listOf(1_650, 1_650))
        trip(t2, 9, 0, "Belo Horizonte", "MG", "Uberlândia", "MG", 540.0, 390_000, tolls = listOf(2_120, 2_120, 1_890))
        trip(t2, 15, 0, "Goiânia", "GO", "Brasília", "DF", 209.0, 160_000, loaded = false)

        // Meses anteriores (para o gráfico de evolução)
        for (back in 1L..5L) {
            trip(t1, 5, back, "São Paulo", "SP", "Ribeirão Preto", "SP", 316.0, 230_000 + back * 9_000, tolls = listOf(2_550, 3_000))
            trip(t1, 14, back, "Campinas", "SP", "Curitiba", "PR", 520.0, 380_000 + back * 6_000, tolls = listOf(4_610, 2_340))
            trip(t2, 10, back, "Uberlândia", "MG", "Goiânia", "GO", 345.0, 290_000 + back * 5_000, tolls = listOf(1_650))
            repo.saveFueling(FuelingEntity(truckId = t1, day = d(6, back), station = "Posto Rodovia", liters = 380.0,
                pricePerLiterCents = 609, totalCents = 231_420, fullTank = false))
            repo.saveExpense(ExpenseEntity(truckId = t1, category = ExpenseCategory.FOOD, description = "Refeições", amountCents = 42_000,
                day = d(15, back), paymentMethod = PaymentMethod.PIX))
        }

        // Abastecimentos do mês (tanque cheio a tanque cheio => média km/L)
        repo.saveFueling(FuelingEntity(truckId = t1, tripId = ida, day = d(2), station = "Posto Graal", odometer = 120_000.0,
            liters = 410.0, pricePerLiterCents = 609, totalCents = 249_690, fullTank = true, paymentMethod = PaymentMethod.FUEL_CARD))
        repo.saveFueling(FuelingEntity(truckId = t1, day = d(9), station = "Posto Castelo", odometer = 121_350.0,
            liters = 432.0, pricePerLiterCents = 615, totalCents = 265_680, fullTank = true, paymentMethod = PaymentMethod.FUEL_CARD))
        repo.saveFueling(FuelingEntity(truckId = t1, day = d(13), station = "Posto Régis", odometer = 122_600.0,
            liters = 401.0, pricePerLiterCents = 599, totalCents = 240_200, fullTank = true, paymentMethod = PaymentMethod.PIX))
        repo.saveFueling(FuelingEntity(truckId = t2, day = d(3), station = "Posto Triângulo", odometer = 286_100.0,
            liters = 300.0, pricePerLiterCents = 605, totalCents = 181_500, fullTank = true, paymentMethod = PaymentMethod.FUEL_CARD))
        repo.saveFueling(FuelingEntity(truckId = t2, day = d(10), station = "Posto Anhanguera", odometer = 287_100.0,
            liters = 290.0, pricePerLiterCents = 612, totalCents = 177_480, fullTank = true, paymentMethod = PaymentMethod.FUEL_CARD))

        // Despesas e manutenção do mês
        repo.saveExpense(ExpenseEntity(truckId = t1, tripId = ida, category = ExpenseCategory.FOOD, description = "Almoço e jantar",
            amountCents = 9_800, day = d(2), paymentMethod = PaymentMethod.PIX))
        repo.saveExpense(ExpenseEntity(truckId = t1, category = ExpenseCategory.LODGING, description = "Pernoite Curitiba",
            amountCents = 16_000, day = d(8), paymentMethod = PaymentMethod.DEBIT))
        repo.saveExpense(ExpenseEntity(truckId = t1, category = ExpenseCategory.TRACKER, description = "Rastreador mensal",
            amountCents = 12_000, day = d(10), paymentMethod = PaymentMethod.TRANSFER))
        repo.saveExpense(ExpenseEntity(truckId = t2, category = ExpenseCategory.INSURANCE, description = "Seguro do caminhão",
            amountCents = 68_000, day = d(10), paymentMethod = PaymentMethod.TRANSFER))
        repo.saveExpense(ExpenseEntity(truckId = t2, category = ExpenseCategory.WASH, description = "Lavagem completa",
            amountCents = 15_000, day = d(11), paymentMethod = PaymentMethod.CASH))
        repo.saveMaintenance(MaintenanceEntity(truckId = t1, type = "Troca de óleo", description = "Óleo e filtros", workshop = "Oficina do Zé",
            amountCents = 125_000, day = d(7), odometer = 120_900.0, nextKm = 140_900.0))
        repo.saveMaintenance(MaintenanceEntity(truckId = t2, type = "Pneus", description = "2 pneus dianteiros", workshop = "Pneus Center",
            amountCents = 280_000, day = d(12), odometer = 286_900.0))

        return "São Paulo - SP → Ribeirão Preto - SP"
    }
}
