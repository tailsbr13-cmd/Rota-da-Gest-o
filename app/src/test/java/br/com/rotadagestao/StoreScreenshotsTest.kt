package br.com.rotadagestao

import android.app.Application
import android.graphics.Bitmap
import android.graphics.Canvas
import android.os.Handler
import android.os.Looper
import android.view.PixelCopy
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.runtime.Composable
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
import br.com.rotadagestao.ui.Routes
import kotlinx.coroutines.runBlocking
import org.junit.Assume.assumeTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File
import java.time.Duration
import java.time.YearMonth

/**
 * Gera as capturas de tela da Google Play a partir das TELAS REAIS do app, com dados de exemplo.
 * 360x640 dp em xxhdpi = 1080 x 1920 px (proporção 9:16 exigida pela Play).
 * Só roda quando pedido (RG_SCREENSHOTS=true, workflow "Capturas da loja").
 * Saída: arquivos PNG na pasta app/build/store-screenshots
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(application = Application::class, sdk = [34], qualifiers = "w360dp-h640dp-port-xxhdpi")
class StoreScreenshotsTest {

    private val out = File("build/store-screenshots").apply { mkdirs() }
    private val log = StringBuilder()

    private fun note(s: String) {
        log.appendLine(s)
        File(out, "diagnostico.txt").writeText(log.toString())
    }

    /** Deixa o tempo passar: tarefas de fundo (banco) e o relógio da tela (animações). */
    private fun pass(ms: Long) {
        var t = 0L
        while (t < ms) {
            Thread.sleep(15)
            shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(50))
            t += 50
        }
    }

    private fun capture(name: String, content: @Composable () -> Unit) {
        try {
            val controller = Robolectric.buildActivity(ComponentActivity::class.java).setup()
            val activity = controller.get()
            activity.setContent { content() }
            pass(4_000)
            val window = activity.window
            val root = window.decorView
            val bmp = Bitmap.createBitmap(root.width, root.height, Bitmap.Config.ARGB_8888)
            var copied = false
            try {
                var result = -1
                PixelCopy.request(window, bmp, { r -> result = r }, Handler(Looper.getMainLooper()))
                pass(300)
                copied = result == PixelCopy.SUCCESS
            } catch (e: Throwable) {
                note("PixelCopy indisponível em $name: ${e.javaClass.simpleName}: ${e.message}")
            }
            if (!copied) root.draw(Canvas(bmp))
            File(out, "$name.png").outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
            note("OK $name ${bmp.width}x${bmp.height} (${if (copied) "PixelCopy" else "View.draw"})")
            controller.pause().stop().destroy()
        } catch (e: Throwable) {
            note("=== ERRO $name: ${e.javaClass.name}: ${e.message}")
            e.stackTrace.take(20).forEach { note("    at $it") }
            var c = e.cause
            while (c != null) { note("  Caused by ${c.javaClass.name}: ${c.message}"); c = c.cause }
        }
    }

    @Test
    fun gerarCapturasDaLoja() {
        assumeTrue("Capturas só são geradas quando pedido", System.getProperty("rg.screenshots") == "true")
        val app = ApplicationProvider.getApplicationContext<Application>()
        Settings.get(app).setAskedNotificationPermission() // não abre o pedido de permissão nas capturas
        val detailTrip = runBlocking { seed(Repository.get(app)) }

        val vm = AppViewModel(app)
        var tries = 0
        while (vm.data.value.trips.size < 10 && tries++ < 200) pass(100)
        note("Dados carregados: ${vm.data.value.trips.size} viagens")

        capture("01-inicio") { RotaApp(vm) }
        capture("02-viagens") { RotaApp(vm, startRoute = Routes.TRIPS) }
        capture("03-detalhe-da-viagem") { RotaApp(vm, startRoute = Routes.TRIPS, openRoute = Routes.tripDetail(detailTrip)) }
        capture("04-abastecimentos") { RotaApp(vm, startRoute = Routes.TRIPS, tripsTab = 1) }
        capture("05-relatorios") { RotaApp(vm, startRoute = Routes.REPORTS) }
        capture("06-despesas") { RotaApp(vm, startRoute = Routes.EXPENSES) }
        capture("07-nova-viagem") { RotaApp(vm, startRoute = Routes.TRIPS, openRoute = Routes.tripForm()) }
    }

    /** Dados de exemplo (fictícios). Retorna o id da viagem mostrada no detalhe. */
    private suspend fun seed(repo: Repository): Long {
        val ym = YearMonth.now()
        fun d(day: Int, back: Long = 0): Long {
            val m = ym.minusMonths(back)
            return m.atDay(day.coerceAtMost(m.lengthOfMonth())).toEpochDay()
        }

        val t1 = repo.saveTruck(TruckEntity(name = "Cavalo 01", model = "Carroceria aberta", year = 2020, plate = "RTA1G23",
            currentKm = 121_400.0, createdDay = d(1, 6)))
        val t2 = repo.saveTruck(TruckEntity(name = "Bitruck 02", model = "Baú", year = 2018, plate = "GST4H56",
            currentKm = 287_400.0, createdDay = d(1, 6)))

        suspend fun trip(truck: Long, day: Int, back: Long, o: String, ou: String, de: String, du: String, km: Double, freight: Long,
                         status: PaymentStatus = PaymentStatus.RECEIVED, received: Long = 0, loaded: Boolean = true,
                         tolls: List<Long> = emptyList()): Long =
            repo.saveTrip(
                TripEntity(truckId = truck, departureDay = d(day, back), arrivalDay = d(day + 1, back), origin = o, originUf = ou,
                    destination = de, destinationUf = du, loaded = loaded, kmMode = KmMode.MANUAL, km = km, freightCents = freight,
                    status = status, receivedCents = if (status == PaymentStatus.RECEIVED) freight else received,
                    receivedDay = if (status == PaymentStatus.PENDING) null else d(day + 2, back)),
                tolls
            )

        val ida = trip(t1, 2, 0, "São Paulo", "SP", "Ribeirão Preto", "SP", 316.0, 250_000, tolls = listOf(2_550, 3_000, 3_000))
        val volta = trip(t1, 4, 0, "Ribeirão Preto", "SP", "São Paulo", "SP", 316.0, 180_000, PaymentStatus.PARTIAL, received = 90_000,
            tolls = listOf(3_000, 3_000, 2_550))
        repo.saveTrip(repo.snapshot().trips.first { it.id == ida }.copy(linkedTripId = volta))
        trip(t1, 8, 0, "Campinas", "SP", "Curitiba", "PR", 520.0, 420_000, PaymentStatus.PENDING, tolls = listOf(4_610, 2_340, 3_980))
        trip(t1, 12, 0, "Curitiba", "PR", "Joinville", "SC", 130.0, 130_000, tolls = listOf(1_970))
        trip(t2, 3, 0, "Uberlândia", "MG", "Goiânia", "GO", 345.0, 310_000, tolls = listOf(1_650, 1_650))
        trip(t2, 9, 0, "Belo Horizonte", "MG", "Uberlândia", "MG", 540.0, 390_000, tolls = listOf(2_120, 2_120, 1_890))
        trip(t2, 15, 0, "Goiânia", "GO", "Brasília", "DF", 209.0, 160_000, loaded = false)

        for (back in 1L..5L) {
            trip(t1, 5, back, "São Paulo", "SP", "Ribeirão Preto", "SP", 316.0, 230_000 + back * 9_000, tolls = listOf(2_550, 3_000))
            trip(t1, 14, back, "Campinas", "SP", "Curitiba", "PR", 520.0, 380_000 + back * 6_000, tolls = listOf(4_610, 2_340))
            trip(t2, 10, back, "Uberlândia", "MG", "Goiânia", "GO", 345.0, 290_000 + back * 5_000, tolls = listOf(1_650))
            repo.saveFueling(FuelingEntity(truckId = t1, day = d(6, back), station = "Posto Rodovia", liters = 290.0,
                pricePerLiterCents = 609, totalCents = 176_610, fullTank = false))
            repo.saveExpense(ExpenseEntity(truckId = t1, category = ExpenseCategory.FOOD, description = "Refeições", amountCents = 42_000,
                day = d(15, back), paymentMethod = PaymentMethod.PIX))
        }

        // Consumo realista (~3,2 km/L), tanque cheio a tanque cheio
        repo.saveFueling(FuelingEntity(truckId = t1, tripId = ida, day = d(2), station = "Posto Graal", odometer = 120_000.0,
            liters = 105.0, pricePerLiterCents = 609, totalCents = 63_945, fullTank = true, paymentMethod = PaymentMethod.FUEL_CARD))
        repo.saveFueling(FuelingEntity(truckId = t1, day = d(8), station = "Posto Castelo", odometer = 120_700.0,
            liters = 220.0, pricePerLiterCents = 615, totalCents = 135_300, fullTank = true, paymentMethod = PaymentMethod.FUEL_CARD))
        repo.saveFueling(FuelingEntity(truckId = t1, day = d(13), station = "Posto Régis", odometer = 121_400.0,
            liters = 218.0, pricePerLiterCents = 599, totalCents = 130_582, fullTank = true, paymentMethod = PaymentMethod.PIX))
        repo.saveFueling(FuelingEntity(truckId = t2, day = d(3), station = "Posto Triângulo", odometer = 286_100.0,
            liters = 110.0, pricePerLiterCents = 605, totalCents = 66_550, fullTank = true, paymentMethod = PaymentMethod.FUEL_CARD))
        repo.saveFueling(FuelingEntity(truckId = t2, day = d(10), station = "Posto Anhanguera", odometer = 287_000.0,
            liters = 280.0, pricePerLiterCents = 612, totalCents = 171_360, fullTank = true, paymentMethod = PaymentMethod.FUEL_CARD))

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
            amountCents = 280_000, day = d(12, 1), odometer = 284_900.0))

        return ida
    }
}
