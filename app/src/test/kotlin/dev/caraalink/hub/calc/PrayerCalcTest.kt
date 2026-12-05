package dev.caraalink.hub.calc

import dev.caraalink.hub.core.PrayerName
import java.time.Duration
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZonedDateTime
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * U-PR-1..3. Reference times are the Egyptian General Authority of Survey table as published for
 * 2 Dec 2025 (Cairo, Alexandria), plus fixed values for other cities/seasons; tolerance ±2 min.
 */
class PrayerCalcTest {
    private val zone = ZoneId.of("Africa/Cairo")
    private val cairo = LatLon.CAIRO
    private val alex = LatLon(31.2001, 29.9187)
    private val aswan = LatLon(24.0889, 32.8998)

    private fun check(place: LatLon, date: String, vararg hm: String) {
        val got = PrayerCalc.times(LocalDate.parse(date), place.lat, place.lon, zone)
        assertEquals(6, got.size)
        hm.forEachIndexed { i, want ->
            val diff = Duration.between(LocalTime.parse(want), got[i].at.toLocalTime().withSecond(0).withNano(0)).toMinutes()
            assertTrue("$date ${got[i].name}: got ${got[i].at.toLocalTime()} want $want", kotlin.math.abs(diff) <= 2)
        }
    }

    /** U-PR-1: Cairo matches the official Egyptian authority table within ±2 min. */
    @Test fun cairo_matches_egyptian_authority() {
        check(cairo, "2025-12-02", "05:02", "06:34", "11:44", "14:35", "16:55", "18:17")
    }

    @Test fun cairo_hub_preview_day() {
        check(cairo, "2026-12-05", "05:04", "06:36", "11:47", "14:36", "16:55", "18:17")
    }

    /** U-PR-2: other cities and seasons, including both sides of the summer-time change. */
    @Test fun alexandria_and_aswan_across_seasons() {
        check(alex, "2025-12-02", "05:09", "06:42", "11:50", "14:38", "16:57", "18:20")
        check(alex, "2026-03-15", "04:43", "06:11", "12:10", "15:35", "18:08", "19:27")
        check(alex, "2026-07-01", "04:12", "06:00", "13:05", "16:43", "20:08", "21:43") // summer time (UTC+3)
        check(aswan, "2026-04-30", "04:47", "06:15", "12:47", "16:13", "19:17", "20:35")
        check(aswan, "2026-10-30", "04:30", "05:53", "11:33", "14:45", "17:10", "18:25") // after summer time ends
        check(cairo, "2026-04-30", "04:39", "06:13", "12:53", "16:29", "19:32", "20:56")
    }

    @Test fun times_are_in_order() {
        val t = PrayerCalc.times(LocalDate.parse("2026-12-05"), cairo.lat, cairo.lon, zone)
        assertEquals(listOf(PrayerName.FAJR, PrayerName.SUNRISE, PrayerName.DHUHR, PrayerName.ASR, PrayerName.MAGHRIB, PrayerName.ISHA), t.map { it.name })
        assertTrue(t.zipWithNext().all { (a, b) -> a.at.isBefore(b.at) })
    }

    /** U-PR-3: after Isha the next prayer is tomorrow's Fajr. */
    @Test fun next_after_isha_is_tomorrow_fajr() {
        val now = ZonedDateTime.of(2026, 12, 5, 22, 0, 0, 0, zone)
        val n = PrayerCalc.next(now, cairo.lat, cairo.lon)
        assertEquals(PrayerName.FAJR, n.name)
        assertEquals(LocalDate.parse("2026-12-06"), n.at.toLocalDate())
    }

    @Test fun next_skips_sunrise() {
        val now = ZonedDateTime.of(2026, 12, 5, 5, 30, 0, 0, zone)
        assertEquals(PrayerName.DHUHR, PrayerCalc.next(now, cairo.lat, cairo.lon).name)
        val afternoon = ZonedDateTime.of(2026, 12, 5, 16, 34, 0, 0, zone)
        assertEquals(PrayerName.MAGHRIB, PrayerCalc.next(afternoon, cairo.lat, cairo.lon).name)
    }

    @Test fun live_source_reports_prayer_when_its_time_comes() {
        val clock = MutableClock(ZonedDateTime.of(2026, 12, 5, 16, 54, 0, 0, zone))
        val src = LivePrayerSource(clock, { cairo }, { 0 })
        assertEquals(PrayerName.MAGHRIB, src.next.value!!.name)
        assertEquals(null, src.update())
        clock.now = ZonedDateTime.of(2026, 12, 5, 16, 56, 0, 0, zone)
        assertEquals(PrayerName.MAGHRIB, src.update()?.name)
        assertEquals(PrayerName.ISHA, src.next.value!!.name)
        assertEquals(null, src.update()) // fires once
    }
}

/** A settable java.time.Clock for tests. */
class MutableClock(var now: ZonedDateTime) : java.time.Clock() {
    override fun getZone(): ZoneId = now.zone
    override fun withZone(zone: ZoneId?): java.time.Clock = this
    override fun instant(): java.time.Instant = now.toInstant()
}
