package dev.caraalink.hub.ui.ws4

import dev.caraalink.hub.core.FuelFill
import dev.caraalink.hub.core.MaintItem
import dev.caraalink.hub.ui.fuel.FuelStats
import dev.caraalink.hub.ui.maint.MaintStatus
import dev.caraalink.hub.ui.speedo.ZeroToHundred
import dev.caraalink.hub.ui.trips.LatLon
import dev.caraalink.hub.ui.trips.Polyline
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.YearMonth
import java.time.ZoneId
import java.time.ZonedDateTime

/** Plain-JVM tests for the calculations behind the WS4 screens. */
class Ws4LogicTest {

    // --- Polyline ---

    @Test fun polylineDecodesGoogleSample() {
        val pts = Polyline.decode("_p~iF~ps|U_ulLnnqC_mqNvxq`@")
        assertEquals(3, pts.size)
        assertEquals(38.5, pts[0].lat, 1e-5); assertEquals(-120.2, pts[0].lon, 1e-5)
        assertEquals(40.7, pts[1].lat, 1e-5); assertEquals(-120.95, pts[1].lon, 1e-5)
        assertEquals(43.252, pts[2].lat, 1e-5); assertEquals(-126.453, pts[2].lon, 1e-5)
    }

    @Test fun polylineRoundTrips() {
        val pts = listOf(LatLon(30.0444, 31.2357), LatLon(30.0601, 31.2502), LatLon(30.0723, 31.3301))
        val back = Polyline.decode(Polyline.encode(pts))
        assertEquals(pts.size, back.size)
        pts.zip(back).forEach { (a, b) -> assertEquals(a.lat, b.lat, 1e-5); assertEquals(a.lon, b.lon, 1e-5) }
    }

    @Test fun polylineToleratesGarbage() {
        assertTrue(Polyline.decode("").isEmpty())
        Polyline.decode("~~~~~") // must not throw
    }

    @Test fun projectKeepsNorthUpAndInsideBox() {
        val pts = listOf(LatLon(30.0, 31.0), LatLon(30.1, 31.1))
        val xy = Polyline.project(pts, 400f, 300f, 20f)
        xy.forEach { (x, y) -> assertTrue(x in 0f..400f && y in 0f..300f) }
        assertTrue("north is up", xy[1].second < xy[0].second)
        assertTrue("east is right", xy[1].first > xy[0].first)
    }

    // --- Fuel ---

    private val cairo = ZoneId.of("Africa/Cairo")
    private fun at(y: Int, m: Int, d: Int) = ZonedDateTime.of(y, m, d, 12, 0, 0, 0, cairo).toInstant().toEpochMilli()

    @Test fun monthlySpendGroupsByMonthOldestFirst() {
        val fills = listOf(
            FuelFill(1, at(2026, 12, 1), 20f, 280f, null, true),
            FuelFill(2, at(2026, 12, 3), 10f, 140f, null, false),
            FuelFill(3, at(2026, 10, 9), 30f, 420f, null, true),
        )
        val bars = FuelStats.monthlySpend(fills, YearMonth.of(2026, 12), cairo, months = 3)
        assertEquals(listOf(YearMonth.of(2026, 10), YearMonth.of(2026, 11), YearMonth.of(2026, 12)), bars.map { it.first })
        assertEquals(listOf(420f, 0f, 420f), bars.map { it.second })
    }

    @Test fun lastFillAndOdometer() {
        val fills = listOf(FuelFill(1, 10, 20f, 1f, 15300f, true), FuelFill(2, 30, 20f, 1f, null, true), FuelFill(3, 20, 20f, 1f, 16200f, true))
        assertEquals(2L, FuelStats.lastFill(fills)!!.id)
        assertEquals(16200f, FuelStats.odometerKm(fills)!!, 0f)
        assertNull(FuelStats.odometerKm(emptyList()))
    }

    @Test fun quickAddClamps() {
        assertEquals(1f, FuelStats.clampLiters(0f), 0f)
        assertEquals(80f, FuelStats.clampLiters(500f), 0f)
        assertEquals(17.25f, FuelStats.clampPrice(17.3f), 0f)
        assertEquals(100f, FuelStats.clampPrice(1000f), 0f)
    }

    // --- Maintenance (U-ST-2 shape) ---

    @Test fun oilWith800KmLeftWarns() {
        val oil = MaintItem(1, "oil", everyKm = 5000, everyDays = null, lastKm = 12000f, lastAtMs = null)
        val s = MaintStatus.of(oil, 16200f, 0)
        assertEquals(800, s.kmLeft)
        assertEquals(MaintStatus.Level.WARN, s.level)
        assertEquals(0.84f, s.used, 1e-3f)
    }

    @Test fun overdueIsDueAndFarIsOk() {
        val oil = MaintItem(1, "oil", 5000, null, 12000f, null)
        assertEquals(MaintStatus.Level.DUE, MaintStatus.of(oil, 17100f, 0).level)
        assertEquals(MaintStatus.Level.OK, MaintStatus.of(oil, 13000f, 0).level)
    }

    @Test fun daysIntervalAndUnknown() {
        val day = 86_400_000L
        val licence = MaintItem(3, "licence", null, 365, null, 0)
        val s = MaintStatus.of(licence, null, 322 * day)
        assertEquals(43, s.daysLeft)
        assertEquals(MaintStatus.Level.WARN, s.level) // 43 of 365 days left is under 20 %
        assertEquals(MaintStatus.Level.UNKNOWN, MaintStatus.of(MaintItem(9, "x", null, null, null, null), 1f, 0).level)
    }

    // --- 0-100 ---

    @Test fun zeroToHundredTimesARun() {
        val t = ZeroToHundred()
        assertNull(t.feed(0f, 1_000))
        assertNull(t.feed(30f, 3_000)); assertTrue(t.running)
        assertEquals(9_500L, t.feed(101f, 10_500))
        assertTrue(!t.running)
    }

    @Test fun zeroToHundredNeedsAStopAndTimesOut() {
        val t = ZeroToHundred()
        assertNull(t.feed(120f, 0)) // never stopped: no run
        assertNull(t.feed(0f, 0))
        assertNull(t.feed(100f, 31_000)) // too slow
        assertEquals(8_000L, ZeroToHundred.better(9_000L, 8_000L))
        assertEquals(8_000L, ZeroToHundred.better(8_000L, 9_000L))
        assertEquals(9_000L, ZeroToHundred.better(null, 9_000L))
    }
}
