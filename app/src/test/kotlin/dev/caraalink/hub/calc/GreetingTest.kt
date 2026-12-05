package dev.caraalink.hub.calc

import java.time.LocalTime
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class GreetingTest {
    @Test fun morning_until_noon() {
        assertTrue(Greeting.isMorning(LocalTime.of(5, 0)))
        assertTrue(Greeting.isMorning(LocalTime.of(11, 59)))
        assertFalse(Greeting.isMorning(LocalTime.of(12, 0)))
        assertFalse(Greeting.isMorning(LocalTime.of(23, 30)))
    }

    @Test fun dua_words_light_up_in_order() {
        assertEquals(13, Greeting.DUA_WORDS.size)
        assertEquals(0, Greeting.wordAt(0))
        assertEquals(Greeting.DUA_WORDS.size, Greeting.wordAt(Greeting.DUA_MS))
        val seq = (0..85).map { Greeting.wordAt(it * 100L) }
        assertTrue(seq.zipWithNext().all { (a, b) -> b >= a })
        assertEquals(1, Greeting.wordForChar(Greeting.DUA_WORDS[0].length + 1))
        assertEquals(Greeting.DUA_WORDS.size - 1, Greeting.wordForChar(Greeting.DUA_TEXT.length - 1))
    }

    @Test fun dua_source_setting() {
        assertNull(Ws2Prefs.Values().duaFile)
        assertEquals("/data/x.mp3", Ws2Prefs.Values(duaSource = "file:/data/x.mp3").duaFile)
        assertNull(Ws2Prefs.Values(duaSource = "file:").duaFile)
    }

    @Test fun dua_trim_window() {
        assertEquals(0L to 9_000L, Greeting.trimWindow(9_000, 0, 0))
        assertEquals(1_200L to 7_500L, Greeting.trimWindow(9_000, 1_200, 7_500))
        assertEquals(1_200L to 9_000L, Greeting.trimWindow(9_000, 1_200, 0))
        // Start past the end or an end before the start: ignore the bad mark.
        assertEquals(0L to 9_000L, Greeting.trimWindow(9_000, 12_000, 0))
        assertEquals(3_000L to 9_000L, Greeting.trimWindow(9_000, 3_000, 2_000))
        assertEquals(0L to 9_000L, Greeting.trimWindow(9_000, 0, 20_000))
    }

    @Test fun welcome_car_and_trim_defaults() {
        val v = Ws2Prefs.Values()
        assertEquals("", v.welcomeCar)
        assertEquals(0L, v.duaTrimStartMs)
        assertEquals(0L, v.duaTrimEndMs)
    }
}
