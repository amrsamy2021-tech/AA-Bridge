package dev.caraalink.hub.store

import android.app.Application
import android.database.sqlite.SQLiteDatabase
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import dev.caraalink.hub.core.CarDocument
import dev.caraalink.hub.core.DocumentKind
import dev.caraalink.hub.core.DriveEvent
import dev.caraalink.hub.core.DriveEventKind
import dev.caraalink.hub.core.Expense
import dev.caraalink.hub.core.ExpenseCategory
import dev.caraalink.hub.core.Hazard
import dev.caraalink.hub.core.HazardKind
import dev.caraalink.hub.core.HazardSource
import dev.caraalink.hub.core.PerfKind
import dev.caraalink.hub.core.PerfRun
import dev.caraalink.hub.core.SpeedSample
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/** WS0b: database v1 → v2 keeps v1 data and adds the FEATURES-v3 tables; the v3 repositories round-trip. */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [34], application = Application::class)
class RoomV3Test {
    private val ctx get() = ApplicationProvider.getApplicationContext<Application>()

    /** The v1 schema exactly as Room 2.6 created it (PLAN §2 tables). */
    private val v1 = listOf(
        "CREATE TABLE IF NOT EXISTS `trips` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `startMs` INTEGER NOT NULL, " +
            "`endMs` INTEGER NOT NULL, `km` REAL NOT NULL, `maxKmh` REAL NOT NULL, `avgKmh` REAL NOT NULL, `costEgp` REAL, " +
            "`startLabel` TEXT, `endLabel` TEXT, `polyline` TEXT NOT NULL)",
        "CREATE TABLE IF NOT EXISTS `fuel_fills` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `atMs` INTEGER NOT NULL, " +
            "`liters` REAL NOT NULL, `priceEgp` REAL NOT NULL, `odometerKm` REAL, `full` INTEGER NOT NULL)",
        "CREATE TABLE IF NOT EXISTS `maint_items` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `name` TEXT NOT NULL, " +
            "`everyKm` INTEGER, `everyDays` INTEGER, `lastKm` REAL, `lastAtMs` INTEGER)",
        "CREATE TABLE IF NOT EXISTS `parking` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `lat` REAL NOT NULL, " +
            "`lon` REAL NOT NULL, `atMs` INTEGER NOT NULL, `label` TEXT)",
    )

    @Test fun migratesOneToTwoKeepingTrips() = runBlocking {
        val name = "hub-migration-test.db"
        ctx.deleteDatabase(name)
        SQLiteDatabase.openOrCreateDatabase(ctx.getDatabasePath(name).apply { parentFile?.mkdirs() }, null).use { raw ->
            v1.forEach(raw::execSQL)
            raw.execSQL("INSERT INTO trips (startMs, endMs, km, maxKmh, avgKmh, polyline) VALUES (1, 2, 12.5, 80, 40, '')")
            raw.version = 1
        }
        val db = Room.databaseBuilder(ctx, HubDatabase::class.java, name)
            .addMigrations(MIGRATION_1_2).allowMainThreadQueries().build()
        try {
            assertEquals(12.5f, db.trips().all().first().single().km, 0f)
            val id = RoomExpenseRepo(db.expenses()).upsert(Expense(0, 5, ExpenseCategory.WASH, 150f, null, null))
            assertEquals(ExpenseCategory.WASH, RoomExpenseRepo(db.expenses()).expenses.first().single { it.id == id }.category)
            RoomDriveEventRepo(db.driveEvents()).add(DriveEvent(0, 3, DriveEventKind.HARD_ACCEL, 9f, null, null))
            assertEquals(1, db.driveEvents().since(0).first().size)
        } finally {
            db.close()
            ctx.deleteDatabase(name)
        }
    }

    @Test fun repositoriesRoundTrip() = runBlocking {
        val db = HubDatabase.inMemory(ctx)
        try {
            val docs = RoomDocumentRepo(db.documents())
            val docId = docs.upsert(CarDocument(0, DocumentKind.INSURANCE, null, 20_437, 14))
            docs.upsert(CarDocument(docId, DocumentKind.INSURANCE, "Allianz", 20_500, 7))
            assertEquals(listOf(CarDocument(docId, DocumentKind.INSURANCE, "Allianz", 20_500, 7)), docs.documents.first())

            val hazards = RoomHazardRepo(db.hazards())
            val user = hazards.upsert(Hazard(0, HazardKind.CAMERA, HazardSource.USER, 30.0, 31.2, 90f, 80, 1, 1, null))
            hazards.replaceOsm(listOf(Hazard(0, HazardKind.CAMERA, HazardSource.USER, 30.1, 31.3, null, 90, 0, 2, null)))
            hazards.replaceOsm(listOf(Hazard(0, HazardKind.CAMERA, HazardSource.OSM, 30.2, 31.4, null, 100, 0, 3, null)))
            val all = hazards.all.first()
            assertEquals(2, all.size)
            assertEquals(HazardSource.USER, all.single { it.id == user }.source)
            assertEquals(100, all.single { it.source == HazardSource.OSM }.limitKmh)

            val expenses = RoomExpenseRepo(db.expenses())
            val e = expenses.upsert(Expense(0, 10, ExpenseCategory.FINES, 200f, "سرعة", 12_000f))
            expenses.delete(e)
            assertEquals(emptyList<Expense>(), expenses.expenses.first())

            val events = RoomDriveEventRepo(db.driveEvents())
            events.add(DriveEvent(0, 1_000, DriveEventKind.HARD_BRAKE, 14f, 31.2, 29.9))
            events.add(DriveEvent(0, 5_000, DriveEventKind.OVER_LIMIT, 12f, null, null))
            assertEquals(listOf(DriveEventKind.OVER_LIMIT), events.since(2_000).first().map { it.kind })

            val perf = RoomPerfRepo(db.perfRuns())
            val curve = listOf(SpeedSample(0, 0f), SpeedSample(4_200, 61.5f), SpeedSample(11_300, 100f))
            perf.add(PerfRun(0, 9_000, PerfKind.ZERO_100, 11.3f, 3f, curve))
            assertEquals(curve, perf.runs.first().single().curve)
        } finally {
            db.close()
        }
    }

    @Test fun curveCodecSkipsBrokenParts() {
        assertEquals(listOf(SpeedSample(10, 5.5f)), RoomPerfRepo.decodeCurve("10:5.5;x:1;7;"))
        assertEquals("", RoomPerfRepo.encodeCurve(emptyList()))
        assertEquals(emptyList<SpeedSample>(), RoomPerfRepo.decodeCurve(""))
    }
}
