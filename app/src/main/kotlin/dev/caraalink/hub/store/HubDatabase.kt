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
    entities = [TripEntity::class, FuelFillEntity::class, MaintEntity::class, ParkingEntity::class],
    version = 1,
    exportSchema = false,
)
abstract class HubDatabase : RoomDatabase() {
    abstract fun trips(): TripDao
    abstract fun fuel(): FuelDao
    abstract fun maint(): MaintDao
    abstract fun parking(): ParkingDao

    companion object {
        @Volatile private var instance: HubDatabase? = null

        fun get(context: Context): HubDatabase = instance ?: synchronized(this) {
            instance ?: Room.databaseBuilder(context.applicationContext, HubDatabase::class.java, "hub.db")
                .build().also { instance = it }
        }

        /** For tests: an in-memory database. */
        fun inMemory(context: Context): HubDatabase =
            Room.inMemoryDatabaseBuilder(context, HubDatabase::class.java).allowMainThreadQueries().build()
    }
}
