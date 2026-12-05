package dev.caraalink.hub.store

import android.app.Application
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import dev.caraalink.hub.core.FuelFill
import dev.caraalink.hub.core.MaintItem
import dev.caraalink.hub.core.ParkingSpot
import dev.caraalink.hub.core.Trip
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

@RunWith(AndroidJUnit4::class)
@Config(sdk = [34], application = Application::class)
class RoomReposTest {
    private val ctx: Application = ApplicationProvider.getApplicationContext()
    private val db = HubDatabase.inMemory(ctx)

    @After fun close() = db.close()

    private fun trip(km: Float, start: Long) = Trip(0, start, start + 600_000, km, 80f, 40f, 12f, null, null, "_p~iF~ps|U")

    @Test
    fun tripsPersistAcrossRestart() = runBlocking<Unit> {
        fun open() = Room.databaseBuilder(ctx, HubDatabase::class.java, "restart-test.db").allowMainThreadQueries().build()
        ctx.deleteDatabase("restart-test.db")
        open().let { first ->
            RoomTripRepo(first.trips()).save(trip(12.5f, 1_000))
            RoomTripRepo(first.trips()).save(trip(3.2f, 9_000_000))
            first.close()
        }
        val again = open()
        val list = RoomTripRepo(again.trips()).trips.first()
        assertEquals(listOf(3.2f, 12.5f), list.map { it.km }) // newest first
        assertEquals(setOf(1L, 2L), list.map { it.id }.toSet())
        again.close()
        ctx.deleteDatabase("restart-test.db")
    }

    @Test
    fun savingATripWithItsIdUpdatesIt() = runBlocking<Unit> {
        val repo = RoomTripRepo(db.trips())
        repo.save(trip(10f, 1_000))
        val saved = repo.trips.first().single()
        repo.save(saved.copy(endLabel = "الشغل"))
        assertEquals("الشغل", repo.trips.first().single().endLabel)
    }

    // U-ST-1 through the repository.
    @Test
    fun fuelRepoConsumption() = runBlocking<Unit> {
        val repo = RoomFuelRepo(db.fuel())
        assertNull(repo.litersPer100.first())
        repo.add(FuelFill(0, 1_000, 40f, 560f, 10_000f, full = true))
        repo.add(FuelFill(0, 2_000, 36f, 504f, 10_450f, full = true))
        assertEquals(8.0f, repo.litersPer100.first()!!, 0.001f)
        assertEquals(listOf(2_000L, 1_000L), repo.fills.first().map { it.atMs })
    }

    // U-ST-2 data side: mark done keeps km when none is given, and stamps the date.
    @Test
    fun maintMarkDone() = runBlocking<Unit> {
        val repo = RoomMaintRepo(db.maint(), nowMs = { 77_000L })
        repo.upsert(MaintItem(0, "تغيير الزيت", 5_000, null, 12_000f, 1_000))
        val id = repo.items.first().single().id
        repo.markDone(id, 16_200f)
        repo.items.first().single().let { assertEquals(16_200f, it.lastKm); assertEquals(77_000L, it.lastAtMs) }
        repo.markDone(id, null)
        assertEquals(16_200f, repo.items.first().single().lastKm)
        val s = MaintMath.status(repo.items.first().single(), nowKm = 20_400f, nowMs = 77_000L)
        assertEquals(800f, s.kmLeft!!, 0.01f)
    }

    // U-ST-3 data side: the newest spot wins, old ones are trimmed.
    @Test
    fun parkingKeepsLatest() = runBlocking<Unit> {
        val repo = RoomParkingRepo(db.parking())
        assertNull(repo.last.first())
        for (i in 1..25) repo.save(ParkingSpot(30.0 + i * 0.001, 31.0, i * 1_000L, null))
        assertEquals(25_000L, repo.last.first()!!.atMs)
        assertEquals(30.025, repo.last.first()!!.lat, 1e-9)
    }
}
