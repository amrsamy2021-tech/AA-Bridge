package dev.caraalink.hub.calc

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Parking meter (FEATURES-v3 F4): start, extend, expire, warn time, display. */
class ParkMeterTest {
    private val min = 60_000L
    private val t0 = 1_000_000_000L

    @Test fun startsFromNowAndExtendsOnTop() {
        val m = ParkMeter().add(30, t0)
        assertEquals(t0 + 30 * min, m.endsAtMs)
        assertEquals(t0 + 90 * min, m.add(60, t0 + 10 * min).endsAtMs)
    }

    @Test fun afterExpiryAddingStartsFromNow() {
        val m = ParkMeter().add(30, t0)
        assertTrue(m.expired(t0 + 31 * min))
        assertEquals(0L, m.remainingMs(t0 + 31 * min))
        assertEquals(t0 + 61 * min, m.add(30, t0 + 31 * min).endsAtMs)
    }

    @Test fun stoppedHasNothing() {
        val m = ParkMeter().add(30, t0).stop()
        assertFalse(m.running)
        assertNull(m.remainingMs(t0))
        assertFalse(m.expired(t0))
    }

    @Test fun warnsBeforeTheEndOnlyIfStillAhead() {
        val m = ParkMeter().add(60, t0)
        assertEquals(t0 + 50 * min, m.warnAtMs(10, t0))
        assertNull(m.warnAtMs(10, t0 + 55 * min))
        assertNull(m.warnAtMs(0, t0))
    }

    @Test fun formatRoundsUpToTheMinute() {
        assertEquals("1:12", ParkMeter.format(72 * min))
        assertEquals("0:01", ParkMeter.format(1_000))
        assertEquals("0:00", ParkMeter.format(0))
        assertEquals("2:00", ParkMeter.format(120 * min))
    }
}
