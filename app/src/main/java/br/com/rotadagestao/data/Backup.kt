package br.com.rotadagestao.data

import br.com.rotadagestao.domain.ExpenseCategory
import br.com.rotadagestao.domain.KmMode
import br.com.rotadagestao.domain.PaymentMethod
import br.com.rotadagestao.domain.PaymentStatus
import org.json.JSONArray
import org.json.JSONObject
import java.security.MessageDigest

class BackupException(message: String) : Exception(message)

data class BackupContent(val data: AppData, val settings: Map<String, Any?>, val createdAt: Long) {
    val summary: String
        get() = "${data.trucks.size} caminhões, ${data.trips.size} viagens, ${data.fuelings.size} abastecimentos, " +
            "${data.expenses.size} despesas, ${data.maintenances.size} manutenções, ${data.recurring.size} recorrências, " +
            "${data.closings.size} fechamentos, ${data.tolls.size} pedágios"
}

/**
 * Formato do arquivo:
 * { "app":"rota-da-gestao", "format":1, "createdAt":..., "sha256":"...", "payload":"<json em texto>" }
 * O SHA-256 é calculado sobre o texto exato do payload, permitindo detectar arquivos corrompidos ou alterados.
 */
object Backup {
    const val FORMAT = 1
    private const val APP = "rota-da-gestao"

    private fun sha256(s: String): String =
        MessageDigest.getInstance("SHA-256").digest(s.toByteArray(Charsets.UTF_8)).joinToString("") { "%02x".format(it) }

    // ---------- helpers de JSON ----------
    private fun JSONObject.putN(k: String, v: Any?): JSONObject = put(k, v ?: JSONObject.NULL)
    private fun JSONObject.longOrNull(k: String): Long? = if (!has(k) || isNull(k)) null else getLong(k)
    private fun JSONObject.doubleOrNull(k: String): Double? = if (!has(k) || isNull(k)) null else getDouble(k)
    private fun JSONObject.intOrNull(k: String): Int? = if (!has(k) || isNull(k)) null else getInt(k)
    private fun JSONObject.str(k: String): String = if (!has(k) || isNull(k)) "" else getString(k)
    private fun JSONObject.strOrNull(k: String): String? = if (!has(k) || isNull(k)) null else getString(k)
    private inline fun <T> JSONArray.mapObj(f: (JSONObject) -> T): List<T> = (0 until length()).map { f(getJSONObject(it)) }
    private inline fun <reified E : Enum<E>> enumOf(v: String): E =
        enumValues<E>().firstOrNull { it.name == v } ?: throw BackupException("Valor desconhecido no backup: $v")

    // ---------- exportação ----------
    fun export(d: AppData, settings: Map<String, Any?>): String {
        val p = JSONObject()
        p.put("trucks", JSONArray(d.trucks.map {
            JSONObject().put("id", it.id).put("name", it.name).put("brand", it.brand).put("model", it.model)
                .putN("year", it.year).put("plate", it.plate).putN("currentKm", it.currentKm)
                .put("createdDay", it.createdDay).put("notes", it.notes)
        }))
        p.put("trips", JSONArray(d.trips.map {
            JSONObject().put("id", it.id).put("truckId", it.truckId).put("departureDay", it.departureDay)
                .putN("arrivalDay", it.arrivalDay).put("origin", it.origin).put("destination", it.destination)
                .putN("originUf", it.originUf).putN("originIbge", it.originIbge)
                .putN("destinationUf", it.destinationUf).putN("destinationIbge", it.destinationIbge)
                .put("loaded", it.loaded).put("kmMode", it.kmMode.name).putN("odoStart", it.odoStart)
                .putN("odoEnd", it.odoEnd).putN("gpsKm", it.gpsKm).put("km", it.km).put("freightCents", it.freightCents)
                .put("status", it.status.name).put("receivedCents", it.receivedCents).putN("receivedDay", it.receivedDay)
                .putN("linkedTripId", it.linkedTripId).put("notes", it.notes).put("updatedAt", it.updatedAt)
        }))
        p.put("fuelings", JSONArray(d.fuelings.map {
            JSONObject().put("id", it.id).put("truckId", it.truckId).putN("tripId", it.tripId).put("day", it.day)
                .put("station", it.station).putN("odometer", it.odometer).put("liters", it.liters)
                .put("pricePerLiterCents", it.pricePerLiterCents).put("totalCents", it.totalCents)
                .put("fuelType", it.fuelType).put("fullTank", it.fullTank).put("paymentMethod", it.paymentMethod.name)
                .put("notes", it.notes)
        }))
        p.put("expenses", JSONArray(d.expenses.map {
            JSONObject().put("id", it.id).putN("truckId", it.truckId).putN("tripId", it.tripId)
                .put("category", it.category.name).put("description", it.description).put("amountCents", it.amountCents)
                .put("day", it.day).put("paymentMethod", it.paymentMethod.name).put("notes", it.notes)
                .put("personal", it.personal).putN("recurringId", it.recurringId).putN("recurringPeriod", it.recurringPeriod)
        }))
        p.put("maintenances", JSONArray(d.maintenances.map {
            JSONObject().put("id", it.id).put("truckId", it.truckId).put("type", it.type).put("description", it.description)
                .put("workshop", it.workshop).put("amountCents", it.amountCents).put("day", it.day)
                .putN("odometer", it.odometer).putN("nextDay", it.nextDay).putN("nextKm", it.nextKm).put("notes", it.notes)
        }))
        p.put("recurring", JSONArray(d.recurring.map {
            JSONObject().put("id", it.id).putN("truckId", it.truckId).put("category", it.category.name)
                .put("description", it.description).put("amountCents", it.amountCents).put("dayOfMonth", it.dayOfMonth)
                .put("startDay", it.startDay).putN("endDay", it.endDay).put("active", it.active)
                .put("paymentMethod", it.paymentMethod.name)
        }))
        p.put("closings", JSONArray(d.closings.map {
            JSONObject().put("id", it.id).put("periodKey", it.periodKey).put("createdAt", it.createdAt)
                .put("grossCents", it.grossCents).put("receivedCents", it.receivedCents).put("pendingCents", it.pendingCents)
                .put("fuelCents", it.fuelCents).put("tollCents", it.tollCents).put("maintenanceCents", it.maintenanceCents)
                .put("otherCents", it.otherCents).put("km", it.km).put("tripCount", it.tripCount)
                .put("resultCents", it.resultCents).put("notified", it.notified).put("modifiedAfter", it.modifiedAfter)
                .putN("modifiedAt", it.modifiedAt)
        }))
        p.put("tolls", JSONArray(d.tolls.map {
            JSONObject().put("id", it.id).put("tripId", it.tripId).put("truckId", it.truckId)
                .put("position", it.position).put("amountCents", it.amountCents)
        }))
        val s = JSONObject()
        settings.forEach { (k, v) -> s.putN(k, v) }
        p.put("settings", s)

        val payload = p.toString()
        return JSONObject()
            .put("app", APP)
            .put("format", FORMAT)
            .put("createdAt", System.currentTimeMillis())
            .put("sha256", sha256(payload))
            .put("payload", payload)
            .toString(2)
    }

    // ---------- importação + validação ----------
    fun parseAndValidate(text: String): BackupContent {
        val root = try { JSONObject(text) } catch (e: Exception) { throw BackupException("O arquivo não é um backup válido do Rota da Gestão.") }
        if (root.optString("app") != APP) throw BackupException("Este arquivo não foi gerado pelo Rota da Gestão.")
        val format = root.optInt("format", -1)
        if (format < 1 || format > FORMAT) throw BackupException("Versão de backup não suportada ($format). Atualize o aplicativo.")
        val payload = root.optString("payload", "")
        if (payload.isEmpty()) throw BackupException("Backup vazio.")
        if (sha256(payload) != root.optString("sha256")) throw BackupException("O arquivo de backup está corrompido ou foi alterado (verificação de integridade falhou).")

        val p = try { JSONObject(payload) } catch (e: Exception) { throw BackupException("Conteúdo do backup ilegível.") }
        try {
            val trucks = p.getJSONArray("trucks").mapObj {
                TruckEntity(it.getLong("id"), it.getString("name"), it.str("brand"), it.str("model"), it.intOrNull("year"),
                    it.str("plate"), it.doubleOrNull("currentKm"), it.getLong("createdDay"), it.str("notes"))
            }
            val trips = p.getJSONArray("trips").mapObj {
                TripEntity(
                    id = it.getLong("id"), truckId = it.getLong("truckId"), departureDay = it.getLong("departureDay"),
                    arrivalDay = it.longOrNull("arrivalDay"), origin = it.str("origin"), destination = it.str("destination"),
                    originUf = it.strOrNull("originUf"), originIbge = it.intOrNull("originIbge"),
                    destinationUf = it.strOrNull("destinationUf"), destinationIbge = it.intOrNull("destinationIbge"),
                    loaded = it.getBoolean("loaded"), kmMode = enumOf<KmMode>(it.getString("kmMode")),
                    odoStart = it.doubleOrNull("odoStart"), odoEnd = it.doubleOrNull("odoEnd"), gpsKm = it.doubleOrNull("gpsKm"),
                    km = it.getDouble("km"), freightCents = it.getLong("freightCents"),
                    status = enumOf<PaymentStatus>(it.getString("status")), receivedCents = it.getLong("receivedCents"),
                    receivedDay = it.longOrNull("receivedDay"), linkedTripId = it.longOrNull("linkedTripId"),
                    notes = it.str("notes"), updatedAt = it.getLong("updatedAt")
                )
            }
            val fuelings = p.getJSONArray("fuelings").mapObj {
                FuelingEntity(it.getLong("id"), it.getLong("truckId"), it.longOrNull("tripId"), it.getLong("day"), it.str("station"),
                    it.doubleOrNull("odometer"), it.getDouble("liters"), it.getLong("pricePerLiterCents"), it.getLong("totalCents"),
                    it.str("fuelType"), it.getBoolean("fullTank"), enumOf<PaymentMethod>(it.getString("paymentMethod")), it.str("notes"))
            }
            val expenses = p.getJSONArray("expenses").mapObj {
                ExpenseEntity(it.getLong("id"), it.longOrNull("truckId"), it.longOrNull("tripId"), enumOf<ExpenseCategory>(it.getString("category")),
                    it.str("description"), it.getLong("amountCents"), it.getLong("day"), enumOf<PaymentMethod>(it.getString("paymentMethod")),
                    it.str("notes"), it.getBoolean("personal"), it.longOrNull("recurringId"), it.strOrNull("recurringPeriod"))
            }
            val maints = p.getJSONArray("maintenances").mapObj {
                MaintenanceEntity(it.getLong("id"), it.getLong("truckId"), it.getString("type"), it.str("description"), it.str("workshop"),
                    it.getLong("amountCents"), it.getLong("day"), it.doubleOrNull("odometer"), it.longOrNull("nextDay"),
                    it.doubleOrNull("nextKm"), it.str("notes"))
            }
            val recurring = p.getJSONArray("recurring").mapObj {
                RecurringExpenseEntity(it.getLong("id"), it.longOrNull("truckId"), enumOf<ExpenseCategory>(it.getString("category")),
                    it.getString("description"), it.getLong("amountCents"), it.getInt("dayOfMonth"), it.getLong("startDay"),
                    it.longOrNull("endDay"), it.getBoolean("active"), enumOf<PaymentMethod>(it.getString("paymentMethod")))
            }
            val closings = p.getJSONArray("closings").mapObj {
                MonthlyClosingEntity(it.getLong("id"), it.getString("periodKey"), it.getLong("createdAt"), it.getLong("grossCents"),
                    it.getLong("receivedCents"), it.getLong("pendingCents"), it.getLong("fuelCents"), it.getLong("tollCents"),
                    it.getLong("maintenanceCents"), it.getLong("otherCents"), it.getDouble("km"), it.getInt("tripCount"),
                    it.getLong("resultCents"), it.getBoolean("notified"), it.getBoolean("modifiedAfter"), it.longOrNull("modifiedAt"))
            }
            // Backups antigos (antes dos pedágios) não têm esta lista.
            val tolls = p.optJSONArray("tolls")?.mapObj {
                TollEntity(it.getLong("id"), it.getLong("tripId"), it.getLong("truckId"), it.getInt("position"), it.getLong("amountCents"))
            } ?: emptyList()
            val settings = mutableMapOf<String, Any?>()
            p.optJSONObject("settings")?.let { s -> s.keys().forEach { k -> settings[k] = if (s.isNull(k)) null else s.get(k) } }

            val data = AppData(trucks, trips, fuelings, expenses, maints, recurring, closings, tolls = tolls, loaded = true)
            validateIntegrity(data)
            return BackupContent(data, settings, root.optLong("createdAt"))
        } catch (e: BackupException) {
            throw e
        } catch (e: Exception) {
            throw BackupException("Backup incompleto ou com campos inválidos: ${e.message}")
        }
    }

    /** Confere relacionamentos e valores antes de qualquer alteração no banco. */
    fun validateIntegrity(d: AppData) {
        fun fail(msg: String): Nothing = throw BackupException("Integridade: $msg")
        val truckIds = d.trucks.map { it.id }.toSet()
        val tripIds = d.trips.map { it.id }.toSet()
        if (truckIds.size != d.trucks.size) fail("caminhões duplicados")
        if (tripIds.size != d.trips.size) fail("viagens duplicadas")
        d.trips.forEach {
            if (it.truckId !in truckIds) fail("viagem ${it.id} aponta para caminhão inexistente")
            if (it.freightCents < 0 || it.receivedCents < 0 || it.km < 0) fail("viagem ${it.id} com valor negativo")
        }
        d.fuelings.forEach {
            if (it.truckId !in truckIds) fail("abastecimento ${it.id} sem caminhão")
            if (it.tripId != null && it.tripId !in tripIds) fail("abastecimento ${it.id} aponta para viagem inexistente")
            if (it.totalCents < 0 || it.liters < 0) fail("abastecimento ${it.id} com valor negativo")
        }
        d.expenses.forEach {
            if (it.truckId != null && it.truckId !in truckIds) fail("despesa ${it.id} sem caminhão")
            if (it.tripId != null && it.tripId !in tripIds) fail("despesa ${it.id} aponta para viagem inexistente")
            if (it.amountCents < 0) fail("despesa ${it.id} com valor negativo")
        }
        d.maintenances.forEach {
            if (it.truckId !in truckIds) fail("manutenção ${it.id} sem caminhão")
            if (it.amountCents < 0) fail("manutenção ${it.id} com valor negativo")
        }
        d.recurring.forEach {
            if (it.truckId != null && it.truckId !in truckIds) fail("recorrência ${it.id} sem caminhão")
        }
        d.tolls.forEach {
            if (it.tripId !in tripIds) fail("pedágio ${it.id} aponta para viagem inexistente")
            if (it.truckId !in truckIds) fail("pedágio ${it.id} sem caminhão")
            if (it.amountCents < 0) fail("pedágio ${it.id} com valor negativo")
        }
        val keys = d.expenses.filter { it.recurringId != null }.map { "${it.recurringId}|${it.recurringPeriod}" }
        if (keys.size != keys.toSet().size) fail("lançamentos recorrentes duplicados")
    }

    /** Ao restaurar, remove vínculos ida/volta que apontem para viagens inexistentes. */
    fun sanitize(d: AppData): AppData {
        val tripIds = d.trips.map { it.id }.toSet()
        return d.copy(trips = d.trips.map { if (it.linkedTripId != null && it.linkedTripId !in tripIds) it.copy(linkedTripId = null) else it })
    }
}
