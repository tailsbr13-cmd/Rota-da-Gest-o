package br.com.rotadagestao.data

import android.content.Context
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.Update
import androidx.room.Upsert
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import kotlinx.coroutines.flow.Flow

@Dao
interface TruckDao {
    @Query("SELECT * FROM trucks ORDER BY name COLLATE NOCASE")
    fun observe(): Flow<List<TruckEntity>>

    @Query("SELECT * FROM trucks")
    suspend fun all(): List<TruckEntity>

    @Upsert
    suspend fun upsert(e: TruckEntity): Long

    @Delete
    suspend fun delete(e: TruckEntity)

    @Insert
    suspend fun insertAll(list: List<TruckEntity>)

    @Query("DELETE FROM trucks")
    suspend fun clear()
}

@Dao
interface TripDao {
    @Query("SELECT * FROM trips ORDER BY departureDay DESC, id DESC")
    fun observe(): Flow<List<TripEntity>>

    @Query("SELECT * FROM trips")
    suspend fun all(): List<TripEntity>

    @Query("SELECT * FROM trips WHERE id = :id")
    suspend fun get(id: Long): TripEntity?

    @Insert
    suspend fun insert(e: TripEntity): Long

    @Update
    suspend fun update(e: TripEntity)

    @Delete
    suspend fun delete(e: TripEntity)

    @Query("UPDATE trips SET linkedTripId = NULL WHERE linkedTripId = :id")
    suspend fun unlink(id: Long)

    @Query("UPDATE trips SET linkedTripId = :other WHERE id = :id")
    suspend fun setLink(id: Long, other: Long?)

    @Insert
    suspend fun insertAll(list: List<TripEntity>)

    @Query("DELETE FROM trips")
    suspend fun clear()
}

@Dao
interface FuelingDao {
    @Query("SELECT * FROM fuelings ORDER BY day DESC, id DESC")
    fun observe(): Flow<List<FuelingEntity>>

    @Query("SELECT * FROM fuelings")
    suspend fun all(): List<FuelingEntity>

    @Query("SELECT * FROM fuelings WHERE id = :id")
    suspend fun get(id: Long): FuelingEntity?

    @Upsert
    suspend fun upsert(e: FuelingEntity): Long

    @Delete
    suspend fun delete(e: FuelingEntity)

    @Insert
    suspend fun insertAll(list: List<FuelingEntity>)

    @Query("DELETE FROM fuelings")
    suspend fun clear()
}

@Dao
interface ExpenseDao {
    @Query("SELECT * FROM expenses ORDER BY day DESC, id DESC")
    fun observe(): Flow<List<ExpenseEntity>>

    @Query("SELECT * FROM expenses")
    suspend fun all(): List<ExpenseEntity>

    @Query("SELECT * FROM expenses WHERE id = :id")
    suspend fun get(id: Long): ExpenseEntity?

    @Upsert
    suspend fun upsert(e: ExpenseEntity): Long

    /** IGNORE + índice único (recurringId, recurringPeriod) => recorrências nunca duplicam. */
    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertIgnore(e: ExpenseEntity): Long

    @Delete
    suspend fun delete(e: ExpenseEntity)

    @Query("SELECT recurringId || '|' || recurringPeriod FROM expenses WHERE recurringId IS NOT NULL")
    suspend fun generatedKeys(): List<String>

    @Insert
    suspend fun insertAll(list: List<ExpenseEntity>)

    @Query("DELETE FROM expenses")
    suspend fun clear()
}

@Dao
interface MaintenanceDao {
    @Query("SELECT * FROM maintenances ORDER BY day DESC, id DESC")
    fun observe(): Flow<List<MaintenanceEntity>>

    @Query("SELECT * FROM maintenances")
    suspend fun all(): List<MaintenanceEntity>

    @Query("SELECT * FROM maintenances WHERE id = :id")
    suspend fun get(id: Long): MaintenanceEntity?

    @Upsert
    suspend fun upsert(e: MaintenanceEntity): Long

    @Delete
    suspend fun delete(e: MaintenanceEntity)

    @Insert
    suspend fun insertAll(list: List<MaintenanceEntity>)

    @Query("DELETE FROM maintenances")
    suspend fun clear()
}

@Dao
interface RecurringDao {
    @Query("SELECT * FROM recurring_expenses ORDER BY description COLLATE NOCASE")
    fun observe(): Flow<List<RecurringExpenseEntity>>

    @Query("SELECT * FROM recurring_expenses")
    suspend fun all(): List<RecurringExpenseEntity>

    @Upsert
    suspend fun upsert(e: RecurringExpenseEntity): Long

    @Delete
    suspend fun delete(e: RecurringExpenseEntity)

    @Insert
    suspend fun insertAll(list: List<RecurringExpenseEntity>)

    @Query("DELETE FROM recurring_expenses")
    suspend fun clear()
}

@Dao
interface ClosingDao {
    @Query("SELECT * FROM monthly_closings ORDER BY periodKey DESC")
    fun observe(): Flow<List<MonthlyClosingEntity>>

    @Query("SELECT * FROM monthly_closings")
    suspend fun all(): List<MonthlyClosingEntity>

    @Query("SELECT * FROM monthly_closings WHERE periodKey = :key")
    suspend fun get(key: String): MonthlyClosingEntity?

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertIgnore(e: MonthlyClosingEntity): Long

    @Update
    suspend fun update(e: MonthlyClosingEntity)

    @Query("UPDATE monthly_closings SET modifiedAfter = 1, modifiedAt = :at WHERE periodKey = :key")
    suspend fun markModified(key: String, at: Long)

    @Insert
    suspend fun insertAll(list: List<MonthlyClosingEntity>)

    @Query("DELETE FROM monthly_closings")
    suspend fun clear()
}

@Dao
interface TollDao {
    @Query("SELECT * FROM tolls ORDER BY tripId, position")
    fun observe(): Flow<List<TollEntity>>

    @Query("SELECT * FROM tolls")
    suspend fun all(): List<TollEntity>

    @Query("DELETE FROM tolls WHERE tripId = :tripId")
    suspend fun deleteForTrip(tripId: Long)

    @Insert
    suspend fun insertAll(list: List<TollEntity>)

    @Query("DELETE FROM tolls")
    suspend fun clear()
}

@Database(
    entities = [
        TruckEntity::class, TripEntity::class, FuelingEntity::class, ExpenseEntity::class,
        MaintenanceEntity::class, RecurringExpenseEntity::class, MonthlyClosingEntity::class, TollEntity::class
    ],
    version = 3,
    exportSchema = true
)
abstract class AppDatabase : RoomDatabase() {
    abstract fun trucks(): TruckDao
    abstract fun trips(): TripDao
    abstract fun fuelings(): FuelingDao
    abstract fun expenses(): ExpenseDao
    abstract fun maintenances(): MaintenanceDao
    abstract fun recurring(): RecurringDao
    abstract fun closings(): ClosingDao
    abstract fun tolls(): TollDao

    companion object {
        const val NAME = "rota_da_gestao.db"

        /** v1 -> v2: UF e código IBGE de origem/destino. Mantém todos os dados existentes. */
        val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) = MigrationSql.V1_TO_V2.forEach { db.execSQL(it) }
        }

        /** v2 -> v3: tabela de pedágios individuais. Mantém todos os dados existentes. */
        val MIGRATION_2_3 = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) = MigrationSql.V2_TO_V3.forEach { db.execSQL(it) }
        }

        fun build(context: Context): AppDatabase =
            Room.databaseBuilder(context.applicationContext, AppDatabase::class.java, NAME)
                .addMigrations(MIGRATION_1_2, MIGRATION_2_3)
                .build()
    }
}
