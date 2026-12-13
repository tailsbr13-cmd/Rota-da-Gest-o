package br.com.rotadagestao.data

import android.app.Application
import android.content.ContentValues
import android.database.sqlite.SQLiteDatabase
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import br.com.rotadagestao.domain.DayRange
import br.com.rotadagestao.domain.FinanceCalculator
import kotlinx.coroutines.runBlocking
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File
import java.time.LocalDate
import java.time.YearMonth

/**
 * Simula a ATUALIZAÇÃO do app com SQLite de verdade:
 * cria um banco no formato antigo (v1 ou v2) com dados, abre com o app atual (v3)
 * e confere que o Room aceitou a estrutura e que nenhum registro foi perdido.
 */
@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class, sdk = [34])
class RealMigrationTest {

    private val ctx: Application get() = ApplicationProvider.getApplicationContext()
    private val day = LocalDate.of(2026, 12, 10).toEpochDay()

    private fun schemaJson(): JSONObject? {
        val f = listOf(File("schemas"), File("app/schemas")).flatMap { d -> d.walkTopDown().filter { it.name == "3.json" }.toList() }.firstOrNull()
        if (f == null && System.getenv("CI") == "true") throw AssertionError("app/schemas/.../3.json não encontrado")
        return f?.let { JSONObject(it.readText()) }
    }

    /** Monta o banco antigo a partir do esquema atual (v3), removendo o que veio depois. */
    private fun createOldDb(file: File, version: Int, schema: JSONObject) {
        file.delete()
        val db = SQLiteDatabase.openOrCreateDatabase(file, null)
        val entities = schema.getJSONObject("database").getJSONArray("entities")
        for (i in 0 until entities.length()) {
            val e = entities.getJSONObject(i)
            val table = e.getString("tableName")
            if (table == "tolls") continue // tabela criada na v3
            var sql = e.getString("createSql").replace("\${TABLE_NAME}", table)
            if (table == "trips" && version < 2) {
                listOf("`originUf` TEXT, ", "`originIbge` INTEGER, ", "`destinationUf` TEXT, ", "`destinationIbge` INTEGER, ").forEach {
                    assertTrue("formato inesperado do esquema: $it", sql.contains(it))
                    sql = sql.replace(it, "")
                }
            }
            db.execSQL(sql)
            val idx = e.optJSONArray("indices")
            if (idx != null) for (j in 0 until idx.length()) db.execSQL(idx.getJSONObject(j).getString("createSql").replace("\${TABLE_NAME}", table))
        }
        // dados reais de exemplo
        db.insertOrThrow("trucks", null, ContentValues().apply {
            put("id", 1); put("name", "CAMINHÃO LUCELI"); put("brand", "Volkswagen"); put("model", "Constellation"); put("year", 2020)
            put("plate", "EKT-2000"); put("currentKm", 120000.0); put("createdDay", day); put("notes", "")
        })
        db.insertOrThrow("trucks", null, ContentValues().apply {
            put("id", 2); put("name", "Segundo"); put("brand", ""); put("model", ""); put("plate", ""); put("createdDay", day); put("notes", "")
        })
        db.insertOrThrow("trips", null, ContentValues().apply {
            put("id", 10); put("truckId", 1); put("departureDay", day); put("origin", "São Paulo"); put("destination", "Ribeirão Preto")
            put("loaded", 1); put("kmMode", "MANUAL"); put("km", 330.0); put("freightCents", 250_000L); put("status", "RECEIVED")
            put("receivedCents", 250_000L); put("receivedDay", day); put("notes", ""); put("updatedAt", 1L)
            if (version >= 2) { put("originUf", "SP"); put("originIbge", 3550308); put("destinationUf", "SP"); put("destinationIbge", 3543402) }
        })
        db.insertOrThrow("expenses", null, ContentValues().apply {
            put("id", 20); put("truckId", 1); put("tripId", 10); put("category", "TOLL"); put("description", "Pedágio antigo")
            put("amountCents", 5_000L); put("day", day); put("paymentMethod", "PIX"); put("notes", ""); put("personal", 0)
        })
        db.insertOrThrow("fuelings", null, ContentValues().apply {
            put("id", 30); put("truckId", 1); put("tripId", 10); put("day", day); put("station", "Posto"); put("odometer", 120330.0)
            put("liters", 100.0); put("pricePerLiterCents", 600L); put("totalCents", 60_000L); put("fuelType", "Diesel S10")
            put("fullTank", 1); put("paymentMethod", "PIX"); put("notes", "")
        })
        db.version = version
        db.close()
    }

    private fun openCurrent(file: File): AppDatabase =
        Room.databaseBuilder(ctx, AppDatabase::class.java, file.absolutePath)
            .addMigrations(AppDatabase.MIGRATION_1_2, AppDatabase.MIGRATION_2_3)
            .allowMainThreadQueries()
            .build()

    private fun migrateAndCheck(fromVersion: Int) {
        val schema = schemaJson()
        assumeTrue("esquema só existe após compilar com KSP", schema != null)
        val file = File(ctx.cacheDir, "migracao-v$fromVersion.db")
        createOldDb(file, fromVersion, schema!!)

        val db = openCurrent(file)
        try {
            runBlocking {
                // Abrir já executa a migração e a validação de estrutura do Room (falha se divergir).
                val repo = Repository(db)
                val counts = repo.counts()
                assertEquals(2, counts["trucks"]); assertEquals(1, counts["trips"]); assertEquals(1, counts["expenses"])
                assertEquals(1, counts["fuelings"]); assertEquals(0, counts["tolls"])
                assertNull(repo.integrityProblem())

                val trip = db.trips().all().single()
                assertEquals("São Paulo", trip.origin)
                assertEquals(250_000L, trip.freightCents)
                if (fromVersion < 2) assertNull(trip.originUf) else assertEquals("SP", trip.originUf)

                // A versão nova funciona sobre os dados antigos: adiciona pedágios à viagem existente.
                repo.saveTrip(trip, listOf(2_550L, 3_000L, 3_000L))
                assertEquals(3, db.tolls().all().size)
                val ledger = buildLedger(db.trips().all(), db.fuelings().all(), db.expenses().all(), db.maintenances().all(), db.tolls().all())
                val s = FinanceCalculator.summarize(ledger, DayRange.of(YearMonth.of(2026, 12)))
                assertEquals(5_000L + 8_550L, s.tollCents)          // pedágio antigo (despesa) + novos
                assertEquals(60_000L, s.fuelCents)
                assertEquals(250_000L - 60_000L - 13_550L, s.cashResultCents)
            }
        } finally {
            db.close()
            file.delete()
        }

    }

    @Test fun atualizarDaVersao1MantemTodosOsDados() = migrateAndCheck(1)

    @Test fun atualizarDaVersao2MantemTodosOsDados() = migrateAndCheck(2)

    @Test
    fun backupCompletoIdaEVolta() {
        val schema = schemaJson()
        assumeTrue(schema != null)
        val file = File(ctx.cacheDir, "backup.db")
        createOldDb(file, 2, schema!!)
        val db = openCurrent(file)
        try {
            runBlocking {
                val repo = Repository(db)
                repo.saveTrip(db.trips().all().single(), listOf(1_000L, 2_000L))
                val json = Backup.export(repo.snapshot(), mapOf("theme" to "DARK"))
                val parsed = Backup.parseAndValidate(json)
                assertEquals(2, parsed.data.trucks.size)
                assertEquals(2, parsed.data.tolls.size)
                // restaurar em um banco "reinstalado" (vazio)
                repo.replaceAll(Backup.sanitize(parsed.data))
                assertEquals(2, db.tolls().all().size)
                assertEquals(1, db.trips().all().size)
                assertNull(repo.integrityProblem())
                // arquivo adulterado é recusado
                val tampered = json.replace("CAMINHÃO LUCELI", "OUTRO NOME")
                val err = runCatching { Backup.parseAndValidate(tampered) }.exceptionOrNull()
                assertTrue(err is BackupException)
            }
        } finally {
            db.close(); file.delete()
        }
    }
}
