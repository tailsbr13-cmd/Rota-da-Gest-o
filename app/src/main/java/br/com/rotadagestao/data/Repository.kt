package br.com.rotadagestao.data

import android.content.Context
import androidx.room.withTransaction
import br.com.rotadagestao.domain.DayRange
import br.com.rotadagestao.domain.FinanceCalculator
import br.com.rotadagestao.domain.Ledger
import br.com.rotadagestao.domain.RecurrenceCalculator
import br.com.rotadagestao.domain.yearMonthKey
import br.com.rotadagestao.domain.yearMonthOf
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import java.time.LocalDate
import java.time.YearMonth

/** Tudo o que as telas precisam, sempre atualizado a partir do banco. */
data class AppData(
    val trucks: List<TruckEntity> = emptyList(),
    val trips: List<TripEntity> = emptyList(),
    val fuelings: List<FuelingEntity> = emptyList(),
    val expenses: List<ExpenseEntity> = emptyList(),
    val maintenances: List<MaintenanceEntity> = emptyList(),
    val recurring: List<RecurringExpenseEntity> = emptyList(),
    val closings: List<MonthlyClosingEntity> = emptyList(),
    val tolls: List<TollEntity> = emptyList(),
    val loaded: Boolean = false
) {
    val ledger: Ledger by lazy { buildLedger(trips, fuelings, expenses, maintenances, tolls) }
    fun tollsOf(tripId: Long): List<TollEntity> = tolls.filter { it.tripId == tripId }.sortedBy { it.position }
    fun truck(id: Long?): TruckEntity? = trucks.firstOrNull { it.id == id }
    fun trip(id: Long?): TripEntity? = trips.firstOrNull { it.id == id }
    val isEmpty: Boolean get() = trips.isEmpty() && fuelings.isEmpty() && expenses.isEmpty() && maintenances.isEmpty()
}

/** Converte as entidades do banco nos registros usados pelos cálculos. Pedágio usa a data de saída da viagem. */
fun buildLedger(
    trips: List<TripEntity>, fuelings: List<FuelingEntity>, expenses: List<ExpenseEntity>,
    maintenances: List<MaintenanceEntity>, tolls: List<TollEntity>
): Ledger {
    val tripDay = trips.associate { it.id to it.departureDay }
    return Ledger(
        trips = trips.map { it.toRec() },
        fuels = fuelings.map { it.toRec() },
        expenses = expenses.map { it.toRec() },
        maintenances = maintenances.map { it.toRec() },
        tolls = tolls.mapNotNull { t -> tripDay[t.tripId]?.let { day -> t.toRec(day) } }
    )
}

class Repository(private val db: AppDatabase) {

    private val core: Flow<AppData> = combine(
        db.trucks().observe(), db.trips().observe(), db.fuelings().observe(),
        db.expenses().observe(), db.maintenances().observe()
    ) { trucks, trips, fuels, expenses, maints ->
        AppData(trucks, trips, fuels, expenses, maints, loaded = true)
    }

    val data: Flow<AppData> = combine(core, db.recurring().observe(), db.closings().observe(), db.tolls().observe()) { d, rec, closings, tolls ->
        d.copy(recurring = rec, closings = closings, tolls = tolls)
    }

    /** Se o registro pertence a um mês já fechado, marca o fechamento como "alterado depois". */
    private suspend fun touch(vararg days: Long?) {
        val currentKey = yearMonthKey(YearMonth.now())
        for (d in days) {
            if (d == null) continue
            val key = yearMonthKey(yearMonthOf(d))
            if (key == currentKey) continue
            if (db.closings().get(key) != null) db.closings().markModified(key, System.currentTimeMillis())
        }
    }

    // ---------- Caminhões ----------
    suspend fun saveTruck(e: TruckEntity): Long {
        val r = db.trucks().upsert(e)
        return if (e.id != 0L) e.id else r
    }

    suspend fun deleteTruck(e: TruckEntity) = db.trucks().delete(e)

    // ---------- Viagens ----------
    /**
     * Salva a viagem e, se [tolls] não for null, substitui os pedágios dela pelos valores informados
     * (em centavos, na ordem). Tudo numa única transação.
     */
    suspend fun saveTrip(e: TripEntity, tolls: List<Long>? = null): Long = db.withTransaction {
        val now = e.copy(updatedAt = System.currentTimeMillis())
        val id: Long
        if (e.id == 0L) {
            id = db.trips().insert(now)
        } else {
            val old = db.trips().get(e.id)
            db.trips().update(now)
            id = e.id
            touch(old?.departureDay, old?.receivedDay)
            // vínculo removido ou trocado: desfaz o vínculo antigo
            val oldLink: Long? = old?.linkedTripId
            if (oldLink != null && oldLink != e.linkedTripId) db.trips().setLink(oldLink, null)
        }
        // vínculo ida/volta é sempre nos dois sentidos
        val link: Long? = e.linkedTripId
        if (link != null) {
            val other = db.trips().get(link)
            if (other != null) {
                val otherLink: Long? = other.linkedTripId
                if (otherLink != null && otherLink != id) db.trips().setLink(otherLink, null)
                db.trips().setLink(other.id, id)
            }
        }
        // Pedágios: um registro por pedágio, sempre com o caminhão atual da viagem.
        val existingTolls = db.tolls().all().filter { it.tripId == id }
        if (tolls != null) {
            db.tolls().deleteForTrip(id)
            db.tolls().insertAll(tolls.mapIndexed { i, cents -> TollEntity(tripId = id, truckId = e.truckId, position = i + 1, amountCents = cents) })
        } else if (existingTolls.any { it.truckId != e.truckId }) {
            db.tolls().deleteForTrip(id)
            db.tolls().insertAll(existingTolls.map { it.copy(id = 0, truckId = e.truckId) })
        }
        touch(e.departureDay, e.receivedDay)
        id
    }

    suspend fun deleteTrip(e: TripEntity) = db.withTransaction {
        db.trips().unlink(e.id)
        db.trips().delete(e)
        touch(e.departureDay, e.receivedDay)
    }

    // ---------- Abastecimentos ----------
    suspend fun saveFueling(e: FuelingEntity): Long {
        val old = if (e.id != 0L) db.fuelings().get(e.id) else null
        val r = db.fuelings().upsert(e)
        touch(old?.day, e.day)
        // mantém a quilometragem atual do caminhão em dia
        if (e.odometer != null) bumpTruckKm(e.truckId, e.odometer)
        return if (e.id != 0L) e.id else r
    }

    suspend fun deleteFueling(e: FuelingEntity) { db.fuelings().delete(e); touch(e.day) }

    private suspend fun bumpTruckKm(truckId: Long, km: Double) {
        val t = db.trucks().all().firstOrNull { it.id == truckId } ?: return
        if (t.currentKm == null || km > t.currentKm) db.trucks().upsert(t.copy(currentKm = km))
    }

    // ---------- Despesas ----------
    suspend fun saveExpense(e: ExpenseEntity): Long {
        val old = if (e.id != 0L) db.expenses().get(e.id) else null
        val r = db.expenses().upsert(e)
        touch(old?.day, e.day)
        return if (e.id != 0L) e.id else r
    }

    suspend fun deleteExpense(e: ExpenseEntity) { db.expenses().delete(e); touch(e.day) }

    // ---------- Manutenção ----------
    suspend fun saveMaintenance(e: MaintenanceEntity): Long {
        val old = if (e.id != 0L) db.maintenances().get(e.id) else null
        val r = db.maintenances().upsert(e)
        touch(old?.day, e.day)
        if (e.odometer != null) bumpTruckKm(e.truckId, e.odometer)
        return if (e.id != 0L) e.id else r
    }

    suspend fun deleteMaintenance(e: MaintenanceEntity) { db.maintenances().delete(e); touch(e.day) }

    // ---------- Recorrências ----------
    suspend fun saveRecurring(e: RecurringExpenseEntity): Long {
        val r = db.recurring().upsert(e)
        generateRecurring()
        return if (e.id != 0L) e.id else r
    }

    suspend fun deleteRecurring(e: RecurringExpenseEntity) = db.recurring().delete(e)

    /** Gera os lançamentos mensais pendentes até hoje, sem duplicar. Retorna quantos foram criados. */
    suspend fun generateRecurring(today: LocalDate = LocalDate.now()): Int {
        val items = db.recurring().all()
        if (items.isEmpty()) return 0
        val existing = db.expenses().generatedKeys().toSet()
        val pending = RecurrenceCalculator.pending(items.map { it.toRec() }, existing, today)
        var created = 0
        for (p in pending) {
            val r = items.first { it.id == p.recurringId }
            val id = db.expenses().insertIgnore(
                ExpenseEntity(
                    truckId = r.truckId, category = r.category, description = r.description,
                    amountCents = r.amountCents, day = p.day, paymentMethod = r.paymentMethod,
                    notes = "Lançamento automático (recorrente)", recurringId = r.id, recurringPeriod = p.periodKey
                )
            )
            if (id > 0) { created++; touch(p.day) }
        }
        return created
    }

    // ---------- Fechamento mensal ----------
    /**
     * Cria a fotografia do fechamento do mês anterior (se ainda não existir).
     * Retorna o fechamento que ainda precisa ser notificado, ou null.
     */
    suspend fun ensureClosing(today: LocalDate = LocalDate.now()): MonthlyClosingEntity? {
        val prev = YearMonth.from(today).minusMonths(1)
        val key = yearMonthKey(prev)
        var closing = db.closings().get(key)
        if (closing == null) {
            val ledger = buildLedger(db.trips().all(), db.fuelings().all(), db.expenses().all(), db.maintenances().all(), db.tolls().all())
            if (ledger.trips.isEmpty() && ledger.fuels.isEmpty() && ledger.expenses.isEmpty() && ledger.maintenances.isEmpty()) return null
            val s = FinanceCalculator.summarize(ledger, DayRange.of(prev), null)
            db.closings().insertIgnore(
                MonthlyClosingEntity(
                    periodKey = key, createdAt = System.currentTimeMillis(),
                    grossCents = s.grossCents, receivedCents = s.receivedCents, pendingCents = s.pendingCents,
                    fuelCents = s.fuelCents, tollCents = s.tollCents, maintenanceCents = s.maintenanceCents,
                    otherCents = s.otherCents, km = s.km, tripCount = s.tripCount, resultCents = s.cashResultCents
                )
            )
            closing = db.closings().get(key)
        }
        return closing?.takeIf { !it.notified }
    }

    suspend fun markNotified(c: MonthlyClosingEntity) = db.closings().update(c.copy(notified = true))

    // ---------- Backup ----------
    suspend fun snapshot(): AppData = AppData(
        trucks = db.trucks().all(), trips = db.trips().all(), fuelings = db.fuelings().all(),
        expenses = db.expenses().all(), maintenances = db.maintenances().all(),
        recurring = db.recurring().all(), closings = db.closings().all(), tolls = db.tolls().all(), loaded = true
    )

    /** Substitui todos os dados numa única transação: ou restaura tudo, ou nada muda. */
    suspend fun replaceAll(d: AppData) = db.withTransaction {
        db.tolls().clear(); db.closings().clear(); db.recurring().clear(); db.maintenances().clear()
        db.expenses().clear(); db.fuelings().clear(); db.trips().clear(); db.trucks().clear()
        db.trucks().insertAll(d.trucks)
        db.trips().insertAll(d.trips)
        db.fuelings().insertAll(d.fuelings)
        db.expenses().insertAll(d.expenses)
        db.maintenances().insertAll(d.maintenances)
        db.recurring().insertAll(d.recurring)
        db.closings().insertAll(d.closings)
        db.tolls().insertAll(d.tolls)
    }

    // ---------- Saúde do banco (antes/depois de atualizações) ----------
    /** Grava no arquivo principal tudo o que estiver no log do SQLite (WAL). */
    suspend fun checkpoint() {
        db.openHelper.writableDatabase.query("PRAGMA wal_checkpoint(FULL)").use { it.moveToFirst() }
    }

    /** Quantidade de registros por tabela. */
    suspend fun counts(): Map<String, Int> {
        val d = db.openHelper.readableDatabase
        return listOf("trucks", "trips", "fuelings", "tolls", "expenses", "maintenances", "recurring_expenses", "monthly_closings").associateWith { t ->
            d.query("SELECT COUNT(*) FROM $t").use { c -> if (c.moveToFirst()) c.getInt(0) else 0 }
        }
    }

    /** PRAGMA integrity_check + foreign_key_check. Retorna null se estiver tudo certo, ou a descrição do problema. */
    suspend fun integrityProblem(): String? {
        val d = db.openHelper.readableDatabase
        val integrity = d.query("PRAGMA integrity_check").use { c -> if (c.moveToFirst()) c.getString(0) else "sem resposta" }
        if (!integrity.equals("ok", ignoreCase = true)) return "integridade: $integrity"
        val fkProblems = d.query("PRAGMA foreign_key_check").use { it.count }
        if (fkProblems > 0) return "$fkProblems relacionamento(s) inválido(s)"
        return null
    }

    companion object {
        @Volatile private var instance: Repository? = null
        fun get(context: Context): Repository = instance ?: synchronized(this) {
            instance ?: Repository(AppDatabase.build(context)).also { instance = it }
        }
    }
}
