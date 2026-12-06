package dev.caraalink.hub.report

import dev.caraalink.hub.core.DriveEvent
import dev.caraalink.hub.core.DriveEventKind
import dev.caraalink.hub.core.FuelFill
import dev.caraalink.hub.core.Trip
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.YearMonth
import java.time.ZoneId

class ReportTest {
    private val zone = ZoneId.of("Africa/Cairo")
    private fun at(d: Int, h: Int, m: Int = 0, month: Int = 11) =
        LocalDateTime.of(2026, month, d, h, m).atZone(zone).toInstant().toEpochMilli()
    private fun trip(d: Int, h: Int, minutes: Int, km: Float, month: Int = 11) =
        Trip(0, at(d, h, month = month), at(d, h, month = month) + minutes * 60_000L, km, 100f, 50f, null, null, null, "")
    private fun ev(kind: DriveEventKind, ms: Long, v: Float = 12f) = DriveEvent(0, ms, kind, v, null, null)

    /** U-SC-1: a fixture month gives the expected score (±1). */
    @Test fun fixtureMonthScore() {
        // 2,530 km over 61 h; 6 hard brakes, 10 hard starts, 3 % of the time over the limit, 2 late stints.
        val trips = (1..25).map { trip(it, 9, 140, 100f) } +
            listOf(trip(26, 0, 60, 15f), trip(27, 1, 60, 15f), trip(28, 10, 1, 0f))
        val driving = trips.sumOf { it.endMs - it.startMs } / 1000f
        val events = (1..6).map { ev(DriveEventKind.HARD_BRAKE, at(it, 10)) } +
            (1..10).map { ev(DriveEventKind.HARD_ACCEL, at(it, 10, 5)) } +
            listOf(ev(DriveEventKind.OVER_LIMIT, at(3, 10), driving * 0.03f))
        val r = MonthReports.build(YearMonth.of(2026, 11), zone, trips, emptyList(), events, null)
        assertEquals(2_530f, r.km, 0.1f)
        assertEquals(2, r.lateStints)
        assertEquals(3f, r.overLimitPercent, 0.01f)
        // 100 − brakes 1.42 − starts 1.19 − speeding 4.5 − late 6 = 86.9
        assertEquals(87, r.score!!.score)
        assertEquals(DrivingScore.Grade.CALM, DrivingScore.grade(r.score!!.score))
    }

    @Test fun penaltiesAreCappedAndShortMonthsHaveNoScore() {
        assertNull(DrivingScore.of(DrivingScore.Input(20f, 3600f, 0, 0, 0f, 0)))
        val awful = DrivingScore.of(DrivingScore.Input(100f, 7200f, 50, 50, 7200f, 10))!!
        assertEquals(0, awful.score)
        assertEquals(30f, awful.brakes, 0f)
        val clean = DrivingScore.of(DrivingScore.Input(500f, 30_000f, 0, 0, 0f, 0))!!
        assertEquals(100, clean.score)
    }

    @Test fun lateMinutesAcrossMidnight() {
        val t = Trip(0, at(5, 23, 30), at(6, 1, 15), 80f, 0f, 0f, null, null, null, "")
        assertEquals(75L, MonthReports.lateMinutes(t, zone))
        assertEquals(0L, MonthReports.lateMinutes(trip(5, 6, 60, 40f), zone))
    }

    @Test fun badgesAndPreviousMonth() {
        val trips = listOf(trip(2, 8, 600, 820f), trip(4, 20, 60, 50f), trip(6, 21, 60, 50f), trip(8, 22, 60, 50f),
            trip(10, 20, 60, 50f), trip(12, 23, 30, 30f), trip(3, 9, 100, 200f, month = 10))
        val fills = listOf(FuelFill(0, at(3, 9), 60f, 1260f, null, true))
        val r = MonthReports.build(YearMonth.of(2026, 11), zone, trips, fills, emptyList(), overallLitersPer100 = 7.9f)
        val b = r.badges.associateBy { it.kind }
        assertTrue(b.getValue(BadgeKind.KM_1000).earned)
        assertTrue(b.getValue(BadgeKind.NIGHT_DRIVER).earned)
        assertTrue(b.getValue(BadgeKind.ROAD_TRIP).earned)
        assertTrue(b.getValue(BadgeKind.SMOOTH).earned)
        assertTrue(b.getValue(BadgeKind.SAVER).earned) // 60 L / 1,050 km = 5.7 L/100
        assertNotNull(r.previousScore)
    }

    @Test fun weekChallengeCountsCleanTripsSinceSaturday() {
        // Saturday 5 Dec 2026 .. Thursday 10 Dec.
        val trips = listOf(trip(4, 9, 30, 10f, 12), trip(5, 9, 30, 10f, 12), trip(6, 9, 30, 10f, 12), trip(7, 9, 30, 10f, 12))
        val brake = ev(DriveEventKind.HARD_BRAKE, at(6, 9, 10, month = 12))
        val c = MonthReports.weekChallenge(LocalDate.of(2026, 12, 10), zone, trips, listOf(brake))
        assertEquals(2, c.done)
        assertFalse(c.complete)
    }

    @Test fun harshDetectorFromGpsSpeed() {
        val d = HarshDetector()
        var t = 0L
        fun feed(v: Float) = d.update(v, 1_000L * t++)
        assertNull(feed(60f))
        assertNull(feed(55f)) // −5 km/h/s: normal
        val hit = feed(42f) // −13 km/h/s
        assertEquals(DriveEventKind.HARD_BRAKE, hit!!.kind)
        assertNull(feed(28f)) // same stop, inside the cooldown
        assertNull(feed(20f))
        assertNull(feed(20f))
        assertNull(feed(20f))
        assertEquals(DriveEventKind.HARD_ACCEL, feed(31f)!!.kind)
        // Slow crawl in traffic is ignored even when it changes quickly.
        val crawl = HarshDetector()
        assertNull(crawl.update(12f, 0))
        assertNull(crawl.update(0f, 1_000))
    }

    @Test fun overLimitStretches() {
        val m = OverLimitMeter()
        assertNull(m.update(true, 0))
        assertNull(m.update(true, 5_000))
        assertEquals(8f, m.update(false, 8_000)!!, 0f)
        assertNull(m.update(true, 10_000))
        assertNull(m.update(false, 11_000)) // a quick overtake
        assertNull(m.update(true, 20_000))
        assertEquals(4f, m.flush(24_000)!!, 0f)
    }
}
