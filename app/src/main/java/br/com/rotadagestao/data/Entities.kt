package br.com.rotadagestao.data

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import br.com.rotadagestao.domain.ExpenseCategory
import br.com.rotadagestao.domain.ExpenseRec
import br.com.rotadagestao.domain.FuelRec
import br.com.rotadagestao.domain.KmMode
import br.com.rotadagestao.domain.MaintRec
import br.com.rotadagestao.domain.PaymentMethod
import br.com.rotadagestao.domain.PaymentStatus
import br.com.rotadagestao.domain.RecurringRec
import br.com.rotadagestao.domain.TollRec
import br.com.rotadagestao.domain.TripRec

/*
 * Convenções:
 *  - dinheiro em centavos (Long)
 *  - datas em epoch day (Long) => LocalDate.ofEpochDay(...)
 */

@Entity(tableName = "trucks")
data class TruckEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val brand: String = "",
    val model: String = "",
    val year: Int? = null,
    val plate: String = "",
    val currentKm: Double? = null,
    val createdDay: Long,
    val notes: String = ""
) {
    val label: String get() = if (plate.isBlank()) name else "$name · $plate"
}

@Entity(
    tableName = "trips",
    foreignKeys = [ForeignKey(entity = TruckEntity::class, parentColumns = ["id"], childColumns = ["truckId"], onDelete = ForeignKey.CASCADE)],
    indices = [Index("truckId"), Index("departureDay")]
)
data class TripEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val truckId: Long,
    val departureDay: Long,
    val arrivalDay: Long? = null,
    val origin: String = "",
    val destination: String = "",
    /** UF e código IBGE da cidade escolhida na lista (null quando digitada livremente). */
    val originUf: String? = null,
    val originIbge: Int? = null,
    val destinationUf: String? = null,
    val destinationIbge: Int? = null,
    val loaded: Boolean = true,
    val kmMode: KmMode = KmMode.MANUAL,
    val odoStart: Double? = null,
    val odoEnd: Double? = null,
    val gpsKm: Double? = null,
    val km: Double = 0.0,
    val freightCents: Long = 0,
    val status: PaymentStatus = PaymentStatus.PENDING,
    val receivedCents: Long = 0,
    val receivedDay: Long? = null,
    val linkedTripId: Long? = null,
    val notes: String = "",
    val updatedAt: Long = System.currentTimeMillis()
) {
    val originLabel: String get() = cityLabel(origin, originUf)
    val destinationLabel: String get() = cityLabel(destination, destinationUf)
    val route: String get() = listOf(originLabel, destinationLabel).filter { it.isNotBlank() }.joinToString(" → ").ifBlank { "Viagem sem rota" }
    fun toRec() = TripRec(id, truckId, departureDay, km, freightCents, receivedCents, receivedDay, status, loaded)
}

/**
 * Pedágio individual de uma viagem (ligado também ao caminhão).
 * Não é gravado como despesa: entra uma única vez nos relatórios, pela viagem.
 */
@Entity(
    tableName = "tolls",
    foreignKeys = [
        ForeignKey(entity = TripEntity::class, parentColumns = ["id"], childColumns = ["tripId"], onDelete = ForeignKey.CASCADE),
        ForeignKey(entity = TruckEntity::class, parentColumns = ["id"], childColumns = ["truckId"], onDelete = ForeignKey.CASCADE)
    ],
    indices = [Index("tripId"), Index("truckId")]
)
data class TollEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val tripId: Long,
    val truckId: Long,
    val position: Int,
    val amountCents: Long
) {
    fun toRec(day: Long) = TollRec(id, tripId, truckId, day, amountCents)
}

/** "Ribeirão Preto" + "SP" -> "Ribeirão Preto - SP" */
fun cityLabel(name: String, uf: String?): String = if (name.isBlank() || uf.isNullOrBlank()) name else "$name - $uf"

@Entity(
    tableName = "fuelings",
    foreignKeys = [
        ForeignKey(entity = TruckEntity::class, parentColumns = ["id"], childColumns = ["truckId"], onDelete = ForeignKey.CASCADE),
        ForeignKey(entity = TripEntity::class, parentColumns = ["id"], childColumns = ["tripId"], onDelete = ForeignKey.SET_NULL)
    ],
    indices = [Index("truckId"), Index("tripId"), Index("day")]
)
data class FuelingEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val truckId: Long,
    val tripId: Long? = null,
    val day: Long,
    val station: String = "",
    val odometer: Double? = null,
    val liters: Double,
    val pricePerLiterCents: Long,
    val totalCents: Long,
    val fuelType: String = "Diesel S10",
    val fullTank: Boolean = true,
    val paymentMethod: PaymentMethod = PaymentMethod.OTHER,
    val notes: String = ""
) {
    fun toRec() = FuelRec(id, truckId, tripId, day, odometer, liters, totalCents, fullTank)
}

@Entity(
    tableName = "expenses",
    foreignKeys = [
        ForeignKey(entity = TruckEntity::class, parentColumns = ["id"], childColumns = ["truckId"], onDelete = ForeignKey.CASCADE),
        ForeignKey(entity = TripEntity::class, parentColumns = ["id"], childColumns = ["tripId"], onDelete = ForeignKey.SET_NULL)
    ],
    indices = [Index("truckId"), Index("tripId"), Index("day"), Index(value = ["recurringId", "recurringPeriod"], unique = true)]
)
data class ExpenseEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val truckId: Long? = null,
    val tripId: Long? = null,
    val category: ExpenseCategory,
    val description: String = "",
    val amountCents: Long,
    val day: Long,
    val paymentMethod: PaymentMethod = PaymentMethod.OTHER,
    val notes: String = "",
    val personal: Boolean = false,
    val recurringId: Long? = null,
    val recurringPeriod: String? = null
) {
    fun toRec() = ExpenseRec(id, truckId, tripId, day, category, amountCents, personal)
}

@Entity(
    tableName = "maintenances",
    foreignKeys = [ForeignKey(entity = TruckEntity::class, parentColumns = ["id"], childColumns = ["truckId"], onDelete = ForeignKey.CASCADE)],
    indices = [Index("truckId"), Index("day")]
)
data class MaintenanceEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val truckId: Long,
    val type: String,
    val description: String = "",
    val workshop: String = "",
    val amountCents: Long,
    val day: Long,
    val odometer: Double? = null,
    val nextDay: Long? = null,
    val nextKm: Double? = null,
    val notes: String = ""
) {
    fun toRec() = MaintRec(id, truckId, day, amountCents)
}

@Entity(
    tableName = "recurring_expenses",
    foreignKeys = [ForeignKey(entity = TruckEntity::class, parentColumns = ["id"], childColumns = ["truckId"], onDelete = ForeignKey.CASCADE)],
    indices = [Index("truckId")]
)
data class RecurringExpenseEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val truckId: Long? = null,
    val category: ExpenseCategory,
    val description: String,
    val amountCents: Long,
    val dayOfMonth: Int,
    val startDay: Long,
    val endDay: Long? = null,
    val active: Boolean = true,
    val paymentMethod: PaymentMethod = PaymentMethod.OTHER
) {
    fun toRec() = RecurringRec(id, dayOfMonth, startDay, endDay, active)
}

/** Fotografia do fechamento de um mês (consolidado da frota). O histórico nunca é apagado automaticamente. */
@Entity(tableName = "monthly_closings", indices = [Index(value = ["periodKey"], unique = true)])
data class MonthlyClosingEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val periodKey: String,
    val createdAt: Long,
    val grossCents: Long,
    val receivedCents: Long,
    val pendingCents: Long,
    val fuelCents: Long,
    val tollCents: Long,
    val maintenanceCents: Long,
    val otherCents: Long,
    val km: Double,
    val tripCount: Int,
    val resultCents: Long,
    val notified: Boolean = false,
    val modifiedAfter: Boolean = false,
    val modifiedAt: Long? = null
)
