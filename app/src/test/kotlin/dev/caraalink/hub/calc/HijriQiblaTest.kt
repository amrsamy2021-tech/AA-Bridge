package dev.caraalink.hub.calc

import java.time.LocalDate
import java.util.Locale
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class HijriQiblaTest {
    /** U-HJ-1: Hijri date from HijrahDate (Umm al-Qura), with the user's ±day offset. */
    @Test fun hijri_date_and_offset() {
        val d = LocalDate.parse("2026-12-05")
        assertEquals(Hijri.Date(25, 6, 1448), Hijri.of(d))
        assertEquals("25 جمادى الآخرة 1448", Hijri.format(d))
        assertEquals("25 Jumada II 1448", Hijri.format(d, locale = Locale.ENGLISH))
        assertEquals(Hijri.Date(26, 6, 1448), Hijri.of(d, offsetDays = 1))
        assertEquals(Hijri.Date(24, 6, 1448), Hijri.of(d, offsetDays = -1))
        // 1 Ramadan 1447 = 18 Feb 2026 (Umm al-Qura)
        assertEquals(Hijri.Date(1, 9, 1447), Hijri.of(LocalDate.parse("2026-02-18")))
    }

    /** U-QB-1: qibla bearing from Cairo ≈ 136.1°, south-east. */
    @Test fun qibla_from_cairo() {
        val b = Qibla.bearing(LatLon.CAIRO.lat, LatLon.CAIRO.lon)
        assertEquals(136.1, b, 0.5)
        assertEquals(3, Qibla.compassPoint(b)) // SE
        assertEquals(1287.0, Qibla.distanceKm(LatLon.CAIRO.lat, LatLon.CAIRO.lon), 15.0)
    }

    @Test fun qibla_from_alexandria() {
        assertEquals(135.4, Qibla.bearing(31.2001, 29.9187), 0.5)
    }

    @Test fun compass_points_wrap() {
        assertEquals(0, Qibla.compassPoint(359.0))
        assertEquals(0, Qibla.compassPoint(-10.0))
        assertEquals(2, Qibla.compassPoint(90.0))
        assertTrue(Qibla.compassPoint(315.0) == 7)
    }
}
