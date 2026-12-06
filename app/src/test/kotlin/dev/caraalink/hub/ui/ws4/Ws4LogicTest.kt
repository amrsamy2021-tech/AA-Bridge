package dev.caraalink.hub.ui.ws4

import dev.caraalink.hub.core.FuelFill
import dev.caraalink.hub.core.MaintItem
import dev.caraalink.hub.core.Trip
import dev.caraalink.hub.ui.fuel.FuelGrade
import dev.caraalink.hub.ui.fuel.FuelStats
import dev.caraalink.hub.ui.fuel.Refuel
import dev.caraalink.hub.ui.fuel.RefuelDraft
import dev.caraalink.hub.ui.maint.MaintStatus
import dev.caraalink.hub.core.PrayerDay
import dev.caraalink.hub.core.PrayerName
import dev.caraalink.hub.core.PrayerTime
import dev.caraalink.hub.ui.speedo.FaceGeometry
import dev.caraalink.hub.ui.speedo.GaugeNight
import dev.caraalink.hub.ui.speedo.SpeedoStyle
import dev.caraalink.hub.ui.speedo.ZeroToHundred
import dev.caraalink.hub.ui.trips.LatLon
import dev.caraalink.hub.ui.speedo.SpeedGlide
import dev.caraalink.hub.ui.trips.MonthStats
import dev.caraalink.hub.ui.maint.maintArtName
import dev.caraalink.hub.ui.maint.MaintDefaults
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

    // --- Refuel sheet (PLAN 8 #11) ---

    @Test fun refuelConvertsLiveBothWays() {
        val d = RefuelDraft(FuelGrade.G92, 20f) // 500 EGP by default
        assertEquals(500f, d.egp, 0f)
        assertEquals(25f, d.liters, 1e-4f)
        val byL = d.mode(false)
        assertEquals(25f, byL.amount, 0f)
        assertEquals(500f, byL.egp, 1e-3f)
        assertEquals(500f, byL.mode(true).amount, 0f)
    }

    @Test fun refuelStepsAndClamps() {
        val d = RefuelDraft(FuelGrade.G95, 21f, amount = 500f)
        assertEquals(550f, d.step(true).amount, 0f)
        assertEquals(450f, d.step(false).amount, 0f)
        assertEquals(Refuel.MIN_EGP, d.copy(amount = 20f).step(false).amount, 0f)
        val l = d.mode(false).copy(amount = 30f)
        assertEquals(31f, l.step(true).amount, 0f)
        assertEquals(Refuel.MAX_L, l.copy(amount = 80f).step(true).amount, 0f)
    }

    @Test fun refuelOnlyOffers92And95() {
        assertEquals(listOf("92", "95"), FuelGrade.entries.map { it.key })
        assertEquals(19.25f, FuelGrade.G92.defaultPrice, 0f)
        assertEquals(21.00f, FuelGrade.G95.defaultPrice, 0f)
        assertEquals("hub_fuel_price_92", FuelGrade.G92.priceKey)
        assertEquals(listOf(200f, 300f, 500f, 800f), Refuel.EGP_CHIPS)
    }

    @Test fun refuelFillKeepsIdWhenEditing() {
        val fresh = RefuelDraft(FuelGrade.G92, 20f, full = true).toFill(nowMs = 1_000L, odometer = 45_230f)
        assertEquals(1_000L, fresh.id); assertEquals(1_000L, fresh.atMs)
        assertEquals(45_230f, fresh.odometerKm!!, 0f); assertTrue(fresh.full)
        val edited = RefuelDraft(FuelGrade.G92, 20f, amount = 300f, id = 7L, atMs = 500L, odometerKm = 44_000f).toFill(2_000L, 45_230f)
        assertEquals(7L, edited.id); assertEquals(500L, edited.atMs)
        assertEquals(44_000f, edited.odometerKm!!, 0f); assertEquals(15f, edited.liters, 1e-4f)
    }

    @Test fun odometerFromGpsTrips() {
        val trip = { start: Long, km: Float -> Trip(start, start, start + 1, km, 0f, 0f, null, null, null, "") }
        assertNull(Refuel.odometerKm(emptyList(), emptyList()))
        // No reading yet: all GPS km.
        assertEquals(30f, Refuel.odometerKm(emptyList(), listOf(trip(1L, 10f), trip(2L, 20f)))!!, 1e-3f)
        // Reading at a fill: that reading plus trips after it.
        val fill = FuelFill(5L, 5L, 20f, 400f, 1_000f, true)
        assertEquals(1_020f, Refuel.odometerKm(listOf(fill), listOf(trip(1L, 10f), trip(6L, 20f)))!!, 1e-3f)
    }

    // --- Speedometer styles (PLAN 8 #12) ---

    @Test fun speedoStylesCycleAndParse() {
        assertEquals(SpeedoStyle.COCKPIT, SpeedoStyle.of(null))
        assertEquals(SpeedoStyle.COCKPIT, SpeedoStyle.of("nope"))
        assertEquals(SpeedoStyle.LUX, SpeedoStyle.of("lux"))
        assertEquals(listOf("cockpit", "race", "lux", "hud"), SpeedoStyle.entries.map { it.key })
        assertEquals(SpeedoStyle.RACE, SpeedoStyle.COCKPIT.next())
        assertEquals(SpeedoStyle.COCKPIT, SpeedoStyle.HUD.next())
    }

    @Test fun faceAnglesSpanTheDial() {
        assertEquals(-130f, FaceGeometry.angle(0f, FaceGeometry.RACE_SPAN), 1e-4f)
        assertEquals(130f, FaceGeometry.angle(160f, FaceGeometry.RACE_SPAN), 1e-4f)
        assertEquals(0f, FaceGeometry.angle(80f, FaceGeometry.LUX_SPAN), 1e-4f)
        assertEquals(119f, FaceGeometry.angle(250f, FaceGeometry.HUD_SPAN), 1e-4f) // clamped
    }

    @Test fun facesDimFromMaghribToFajr() {
        val zone = ZoneId.of("Africa/Cairo")
        val at = { h: Int, m: Int -> ZonedDateTime.of(2026, 12, 5, h, m, 0, 0, zone) }
        val day = PrayerDay(
            at(0, 0).toLocalDate(),
            listOf(PrayerTime(PrayerName.FAJR, at(5, 10)), PrayerTime(PrayerName.DHUHR, at(11, 50)), PrayerTime(PrayerName.MAGHRIB, at(16, 58))),
            135.4, "",
        )
        assertEquals(1f, GaugeNight.brightness(day, at(12, 0), 0.75f), 0f)
        assertEquals(0.75f, GaugeNight.brightness(day, at(16, 58), 0.75f), 0f)
        assertEquals(0.75f, GaugeNight.brightness(day, at(23, 0), 0.75f), 0f)
        assertEquals(0.75f, GaugeNight.brightness(day, at(4, 0), 0.75f), 0f)
        assertEquals(1f, GaugeNight.brightness(day, at(5, 10), 0.75f), 0f)
        assertEquals(1f, GaugeNight.brightness(null, at(23, 0), 0.75f), 0f) // no prayer times yet: never dim
        assertEquals(0.4f, GaugeNight.clamp(0.1f), 0f)
        assertEquals(0.8f, GaugeNight.clamp(0.79f), 1e-6f)
    }

    // --- PLAN §8 rows 17-18 ---

    @Test fun monthStatsCountsOnlyLast30Days() {
        val now = 100L * 86_400_000L
        val h = 3_600_000L
        fun t(id: Long, start: Long, hours: Float, km: Float, egp: Float?) =
            Trip(id, start, start + (hours * h).toLong(), km, 0f, 0f, egp, null, null, "")
        val m = MonthStats.of(
            listOf(
                t(1, now - 2 * h, 1f, 60f, 50f),
                t(2, now - 10L * 86_400_000L, 0.5f, 20f, null),
                t(3, now - 40L * 86_400_000L, 3f, 300f, 200f), // older than 30 days
            ),
            now,
        )
        assertEquals(2, m.count)
        assertEquals(1.5f, m.hours, 1e-4f)
        assertEquals(50f, m.fuelEgp, 1e-4f)
        assertEquals(80f, m.km, 1e-4f)
        assertEquals(80f / 1.5f, m.avgKmh, 1e-3f)
        assertEquals(0f, MonthStats.of(emptyList(), now).avgKmh, 0f)
    }

    @Test fun maintArtByName() {
        fun item(name: String, km: Int?) = MaintItem(1, name, km, if (km == null) 365 else null, null, null)
        assertEquals("oil", maintArtName(item("تغيير الزيت", 5000)))
        assertEquals("settings", maintArtName(item("فلتر الهوا", 10000)))
        assertEquals("car", maintArtName(item("تجديد الرخصة", null)))
        assertEquals("cal", maintArtName(item("التأمين", null)))
        assertEquals("oil", maintArtName(item("Oil change", 5000)))
        assertEquals("maint", maintArtName(item("فرامل", 20000)))
        assertEquals("cal", maintArtName(item("فحص", null)))
    }

    @Test fun maintDefaultsAreUnsetAndMapToClayArt() {
        val d = MaintDefaults.items("تغيير الزيت", "فلتر الهوا", "تجديد الرخصة", "التأمين")
        assertEquals(listOf("oil", "settings", "car", "cal"), d.map { maintArtName(it) })
        assertTrue(d.all { it.lastKm == null && it.lastAtMs == null })
        assertTrue(d.all { MaintStatus.of(it, 1000f, 0L).level == MaintStatus.Level.UNKNOWN })
    }

    // --- PLAN §8 row 24: gauge glide between fixes ---

    @Test fun speedGlideLooksAheadAtMostHalfASecondAndNeverBelowZero() {
        val g = SpeedGlide()
        g.onSample(50f, 0)
        assertEquals(50f, g.target(400), 1e-4f) // one sample: no trend yet
        g.onSample(60f, 1_000) // +10 km/h per second
        assertEquals(60f, g.target(1_000), 1e-4f)
        assertEquals(62.5f, g.target(1_250), 1e-3f)
        assertEquals(65f, g.target(1_500), 1e-3f)
        assertEquals(65f, g.target(3_000), 1e-3f) // capped at 0.5 s
        g.onSample(4f, 2_000) // hard braking
        assertEquals(0f, g.target(2_500), 0f)
        g.onSample(30f, 9_000) // gap: no trend
        assertEquals(30f, g.target(9_400), 1e-4f)
    }

    @Test fun speedGlideStepIsCriticallyDampedAndQuick() {
        var v = 0f
        repeat(15) { v = SpeedGlide.step(v, 100f, 16f) } // 240 ms of frames
        assertTrue("v=$v", v in 94f..100f)
        assertTrue(SpeedGlide.step(99.9f, 100f, 16f) <= 100f) // no overshoot
    }
}
