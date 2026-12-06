package dev.caraalink.hub.store

import android.content.Context
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Entity
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.Transaction
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import androidx.room.Upsert
import kotlinx.coroutines.flow.Flow

@Entity(tableName = "trips")
data class TripEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val startMs: Long, val endMs: Long, val km: Float, val maxKmh: Float, val avgKmh: Float,
    val costEgp: Float?, val startLabel: String?, val endLabel: String?, val polyline: String,
)

@Entity(tableName = "fuel_fills")
data class FuelFillEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val atMs: Long, val liters: Float, val priceEgp: Float, val odometerKm: Float?, val full: Boolean,
)

@Entity(tableName = "maint_items")
data class MaintEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String, val everyKm: Int?, val everyDays: Int?, val lastKm: Float?, val lastAtMs: Long?,
)

@Entity(tableName = "parking")
data class ParkingEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val lat: Double, val lon: Double, val atMs: Long, val label: String?,
)

// ── FEATURES-v3 tables (WS0b, database version 2). Enums are stored by name. ──

@Entity(tableName = "expenses")
data class ExpenseEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val atMs: Long, val category: String, val amountEgp: Float, val note: String?, val odometerKm: Float?,
)

@Entity(tableName = "car_documents")
data class CarDocumentEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val kind: String, val title: String?, val expiresOnEpochDay: Long, val remindDaysBefore: Int,
)

@Entity(tableName = "hazards")
data class HazardEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val kind: String, val source: String, val lat: Double, val lon: Double, val bearingDeg: Float?,
    val limitKmh: Int?, val confirmations: Int, val createdMs: Long, val note: String?,
)

@Dao
interface ExpenseDao {
    @Query("SELECT * FROM expenses ORDER BY atMs DESC")
    fun all(): Flow<List<ExpenseEntity>>

    @Upsert
    suspend fun upsert(e: ExpenseEntity): Long

    @Query("DELETE FROM expenses WHERE id = :id")
    suspend fun delete(id: Long)
}

@Dao
interface CarDocumentDao {
    @Query("SELECT * FROM car_documents ORDER BY expiresOnEpochDay")
    fun all(): Flow<List<CarDocumentEntity>>

    @Upsert
    suspend fun upsert(d: CarDocumentEntity): Long

    @Query("DELETE FROM car_documents WHERE id = :id")
    suspend fun delete(id: Long)
}

@Dao
interface HazardDao {
    @Query("SELECT * FROM hazards")
    fun all(): Flow<List<HazardEntity>>

    @Upsert
    suspend fun upsert(h: HazardEntity): Long

    @Query("DELETE FROM hazards WHERE id = :id")
    suspend fun delete(id: Long)

    @Query("DELETE FROM hazards WHERE source = 'OSM'")
    suspend fun deleteOsm()

    @Insert
    suspend fun insertAll(h: List<HazardEntity>)

    /** One refresh: the old OSM rows out, the new ones in, user and learned rows untouched. */
    @Transaction
    suspend fun replaceOsm(h: List<HazardEntity>) {
        deleteOsm()
        insertAll(h)
    }
}

/** v1 → v2 (WS0b): the three FEATURES-v3 tables. Nothing in v1 changes. */
val MIGRATION_1_2 = object : Migration(1, 2) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL(
            "CREATE TABLE IF NOT EXISTS `expenses` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `atMs` INTEGER NOT NULL, " +
                "`category` TEXT NOT NULL, `amountEgp` REAL NOT NULL, `note` TEXT, `odometerKm` REAL)",
        )
        db.execSQL(
            "CREATE TABLE IF NOT EXISTS `car_documents` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `kind` TEXT NOT NULL, " +
                "`title` TEXT, `expiresOnEpochDay` INTEGER NOT NULL, `remindDaysBefore` INTEGER NOT NULL)",
        )
        db.execSQL(
            "CREATE TABLE IF NOT EXISTS `hazards` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `kind` TEXT NOT NULL, " +
                "`source` TEXT NOT NULL, `lat` REAL NOT NULL, `lon` REAL NOT NULL, `bearingDeg` REAL, `limitKmh` INTEGER, " +
                "`confirmations` INTEGER NOT NULL, `createdMs` INTEGER NOT NULL, `note` TEXT)",
        )
    }
}

@Dao
interface TripDao {
    @Query("SELECT * FROM trips ORDER BY startMs DESC")
    fun all(): Flow<List<TripEntity>>

    @Upsert
    suspend fun upsert(t: TripEntity): Long
}

@Dao
interface FuelDao {
    @Query("SELECT * FROM fuel_fills ORDER BY atMs DESC")
    fun all(): Flow<List<FuelFillEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(f: FuelFillEntity): Long
}

@Dao
interface MaintDao {
    @Query("SELECT * FROM maint_items ORDER BY id")
    fun all(): Flow<List<MaintEntity>>

    @Upsert
    suspend fun upsert(i: MaintEntity): Long

    @Query("UPDATE maint_items SET lastKm = COALESCE(:km, lastKm), lastAtMs = :atMs WHERE id = :id")
    suspend fun markDone(id: Long, km: Float?, atMs: Long)
}

@Dao
interface ParkingDao {
    @Query("SELECT * FROM parking ORDER BY atMs DESC LIMIT 1")
    fun last(): Flow<ParkingEntity?>

    @Insert
    suspend fun insert(p: ParkingEntity): Long

    /** Keeps the last [keep] spots; older ones are of no use. */
    @Query("DELETE FROM parking WHERE id NOT IN (SELECT id FROM parking ORDER BY atMs DESC LIMIT :keep)")
    suspend fun trim(keep: Int = 20)
}

/** The Hub's own database ("hub.db"), separate from anything v1.3.0 stores. */
@Database(
    entities = [
        TripEntity::class, FuelFillEntity::class, MaintEntity::class, ParkingEntity::class,
        ExpenseEntity::class, CarDocumentEntity::class, HazardEntity::class,
    ],
    // 2 = FEATURES-v3 (WS0b). The next schema change takes 3 and adds MIGRATION_2_3 here; ask the WS0b thread first.
    version = 2,
    exportSchema = false,
)
abstract class HubDatabase : RoomDatabase() {
    abstract fun trips(): TripDao
    abstract fun fuel(): FuelDao
    abstract fun maint(): MaintDao
    abstract fun parking(): ParkingDao
    abstract fun expenses(): ExpenseDao
    abstract fun documents(): CarDocumentDao
    abstract fun hazards(): HazardDao

    companion object {
        @Volatile private var instance: HubDatabase? = null

        fun get(context: Context): HubDatabase = instance ?: synchronized(this) {
            instance ?: Room.databaseBuilder(context.applicationContext, HubDatabase::class.java, "hub.db")
                .addMigrations(MIGRATION_1_2)
                .build().also { instance = it }
        }

        /** For tests: an in-memory database. */
        fun inMemory(context: Context): HubDatabase =
            Room.inMemoryDatabaseBuilder(context, HubDatabase::class.java).allowMainThreadQueries().build()
    }
}
