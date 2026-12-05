package dev.caraalink.hub.drive

import android.Manifest
import android.app.Application
import android.location.Location
import android.location.LocationManager
import android.os.Looper
import android.os.SystemClock
import androidx.preference.PreferenceManager
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import dev.caraalink.hub.store.HubDatabase
import dev.caraalink.hub.store.RoomFuelRepo
import dev.caraalink.hub.store.RoomParkingRepo
import dev.caraalink.hub.store.RoomTripRepo
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import java.time.Duration
import kotlin.math.abs

/** The live source end to end: shadow GPS in, Room out (U-DR-7 and U-ST-3 on the real wiring). */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [34], application = Application::class)
class LiveDriveSourceTest {
    private val ctx: Application = ApplicationProvider.getApplicationContext()
    private val db = HubDatabase.inMemory(ctx)
    private val trips = RoomTripRepo(db.trips())
    private val parking = RoomParkingRepo(db.parking())
    private val fuel = RoomFuelRepo(db.fuel())
    private val lm = ctx.getSystemService(LocationManager::class.java)
    private var nowMs = 0L

    @Before
    fun setUp() {
        shadowOf(ctx).grantPermissions(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION)
        val shadow = shadowOf(lm)
        shadow.setLocationEnabled(true)
        lm.allProviders.forEach { shadow.setProviderEnabled(it, it == LocationManager.GPS_PROVIDER) }
        PreferenceManager.getDefaultSharedPreferences(ctx).edit().putString("speed_limit_kmh", "60").commit()
    }

    @After fun close() = db.close()

    private fun idle() = shadowOf(Looper.getMainLooper()).idle()

    private fun feed(f: GpsFix) {
        nowMs = f.timeMs
        // LocationManager honours the 1 s minimum interval on the (fake) system clock: let a second pass.
        shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(1_000))
        val loc = Location(LocationManager.GPS_PROVIDER).apply {
            latitude = f.lat; longitude = f.lon; time = f.timeMs
            // The interval filter compares elapsed-realtime stamps, so each fix needs its own.
            elapsedRealtimeNanos = SystemClock.elapsedRealtimeNanos()
            f.speedMps?.let { speed = it }; f.accuracyM?.let { accuracy = it }; f.bearingDeg?.let { bearing = it }
        }
        shadowOf(lm).simulateLocation(loc)
        idle()
    }

    @Test
    fun cityTripIsSavedAndParkingSpotKeptOnUnplug() = runBlocking<Unit> {
        val fx = GpsFixture.load("city_trip.csv")
        val source = LiveDriveSource(ctx, trips, parking, fuel, now = { nowMs })
        nowMs = fx.fixes.first().timeMs
        source.start()
        idle()
        var maxSeen = 0f
        var sawOver = false
        for (f in fx.fixes) {
            feed(f)
            maxSeen = maxOf(maxSeen, source.state.value.speedKmh)
            sawOver = sawOver || source.state.value.overLimit
        }
        assertTrue("state ${source.state.value}", source.state.value.hasFix)
        assertFalse(source.state.value.moving)
        assertTrue("limit 60 from settings, fixture peaks at ${fx.refMaxKmh}", sawOver)
        assertEquals(fx.refMaxKmh, maxSeen.toDouble(), 0.01)

        nowMs += 5_000
        source.stop()
        idle()
        val saved = withTimeout(5_000) { trips.trips.first { it.isNotEmpty() } }.single()
        assertTrue("km ${saved.km}", abs(saved.km - fx.refKm) / fx.refKm < 0.02)
        assertEquals(fx.refMaxKmh, saved.maxKmh.toDouble(), 0.01)
        val spot = withTimeout(5_000) { parking.last.first { it != null } }!!
        assertEquals(fx.fixes.last().lat, spot.lat, 1e-6)
        assertEquals(nowMs, spot.atMs)
    }

    @Test
    fun stopWithoutStartSavesNothing() = runBlocking<Unit> {
        val source = LiveDriveSource(ctx, trips, parking, fuel, now = { nowMs })
        source.stop()
        idle()
        assertTrue(trips.trips.first().isEmpty())
    }
}
