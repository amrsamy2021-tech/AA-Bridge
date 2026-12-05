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

    @Test fun dua_lines_advance_in_order() {
        assertEquals(7, Greeting.DUA_LINES.size)
        assertEquals(0, Greeting.lineAt(0))
        assertEquals(Greeting.DUA_LINES.size, Greeting.lineAt(Greeting.DUA_MS))
        val seq = (0..320).map { Greeting.lineAt(it * 100L) }
        assertTrue(seq.zipWithNext().all { (a, b) -> b >= a })
        // Every line gets its turn, and the long sixth line gets more time than the short first one.
        assertEquals((0..7).toSet(), seq.toSet())
        assertTrue(seq.count { it == 5 } > seq.count { it == 0 })
        // Paced over a real recording's length too.
        assertTrue(Greeting.lineAt(40_000, 79_000) in 2..4)
    }

    @Test fun dua_source_setting() {
        assertNull(Ws2Prefs.Values().duaFile)
        assertTrue(Ws2Prefs.Values().duaBundled)
        assertFalse(Ws2Prefs.Values(duaSource = "tts").duaBundled)
        assertFalse(Ws2Prefs.Values(duaSource = "file:/data/x.mp3").duaBundled)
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

    @Test fun dua_line_marks() {
        val m = Ws2Prefs.SAUDIA_LINE_MS
        assertEquals(0, Greeting.lineAtMarks(0, m))
        assertEquals(0, Greeting.lineAtMarks(12_299, m))
        assertEquals(1, Greeting.lineAtMarks(12_300, m))
        assertEquals(3, Greeting.lineAtMarks(30_000, m))
        assertEquals(6, Greeting.lineAtMarks(70_000, m))
        // Bundled uses the Saudia marks; a file uses the user's; TTS none.
        assertEquals(m, Ws2Prefs.Values().lineStartsMs)
        assertNull(Ws2Prefs.Values(duaSource = "tts", duaLineMs = m).lineStartsMs)
        assertNull(Ws2Prefs.Values(duaSource = "file:/x.mp3").lineStartsMs)
        assertEquals(listOf(1L, 2, 3, 4, 5, 6, 7), Ws2Prefs.Values(duaSource = "file:/x.mp3", duaLineMs = listOf(1L, 2, 3, 4, 5, 6, 7)).lineStartsMs)
    }

    @Test fun dua_line_ms_parsing() {
        assertEquals(Ws2Prefs.SAUDIA_LINE_MS, Ws2Prefs.parseLineMs("400,12300,22300,28600,40500,50000,59400"))
        assertEquals(Ws2Prefs.SAUDIA_LINE_MS, Ws2Prefs.parseLineMs(" 400, 12300 ,22300,28600,40500,50000,59400 "))
        assertNull(Ws2Prefs.parseLineMs(null))
        assertNull(Ws2Prefs.parseLineMs(""))
        assertNull(Ws2Prefs.parseLineMs("400,12300"))                       // wrong count
        assertNull(Ws2Prefs.parseLineMs("400,300,22300,28600,40500,50000,59400")) // not rising
        assertNull(Ws2Prefs.parseLineMs("a,b,c,d,e,f,g"))
    }
}
