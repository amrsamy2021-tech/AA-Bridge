package dev.caraalink.hub.calc

import dev.caraalink.hub.core.PrayerDay
import dev.caraalink.hub.core.PrayerName
import dev.caraalink.hub.core.PrayerTime
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZonedDateTime

/** U-AZ-1: morning after Fajr, evening after Asr, none at night; counting, saving, Friday Kahf. */
class AdhkarTest {
    private val cairo = ZoneId.of("Africa/Cairo")
    private val sat = LocalDate.of(2026, 12, 5)

    private fun day(date: LocalDate) = PrayerDay(
        date,
        listOf(
            PrayerName.FAJR to LocalTime.of(5, 8), PrayerName.SUNRISE to LocalTime.of(6, 38),
            PrayerName.DHUHR to LocalTime.of(11, 49), PrayerName.ASR to LocalTime.of(14, 36),
            PrayerName.MAGHRIB to LocalTime.of(16, 57), PrayerName.ISHA to LocalTime.of(18, 21),
        ).map { (n, t) -> PrayerTime(n, ZonedDateTime.of(date, t, cairo)) },
        136.1, "",
    )

    private fun at(date: LocalDate, h: Int, m: Int) = ZonedDateTime.of(date, LocalTime.of(h, m), cairo)

    @Test fun windows() {
        val d = day(sat)
        assertNull(Adhkar.sessionAt(at(sat, 5, 7), d))
        assertEquals(Adhkar.Session.MORNING, Adhkar.sessionAt(at(sat, 5, 8), d))
        assertEquals(Adhkar.Session.MORNING, Adhkar.sessionAt(at(sat, 11, 48), d))
        assertNull(Adhkar.sessionAt(at(sat, 13, 0), d))
        assertEquals(Adhkar.Session.EVENING, Adhkar.sessionAt(at(sat, 16, 34), d))
        assertNull(Adhkar.sessionAt(at(sat, 18, 21), d))
        assertNull(Adhkar.sessionAt(at(sat, 9, 0), null))
    }

    @Test fun tapCountsThenMovesOn() {
        val three = Adhkar.ITEMS.indexOfFirst { it.count == 3 }
        var p = Adhkar.Progress(three)
        p = p.tap(); assertEquals(Adhkar.Progress(three, 1), p)
        p = p.tap(); assertEquals(Adhkar.Progress(three, 2), p)
        p = p.tap(); assertEquals(Adhkar.Progress(three + 1, 0), p)
    }

    @Test fun finishingEveryItemIsDone() {
        var p = Adhkar.Progress()
        repeat(Adhkar.ITEMS.sumOf { it.count }) { p = p.tap() }
        assertTrue(p.done)
        assertEquals(1f, Adhkar.Progress(Adhkar.ITEMS.size).fraction, 0f)
        assertEquals(p, p.tap())
    }

    @Test fun skipAndPrevious() {
        assertEquals(Adhkar.Progress(1, 0), Adhkar.Progress(0, 0).skip())
        assertEquals(Adhkar.Progress(0, 0), Adhkar.Progress(0, 0).previous())
        assertEquals(Adhkar.Progress(2, 0), Adhkar.Progress(3, 2).previous())
    }

    @Test fun savedProgressResetsOnAnotherDayOrSession() {
        val p = Adhkar.Progress(Adhkar.ITEMS.indexOfFirst { it.count == 3 }, 2)
        val saved = Adhkar.encode(sat, Adhkar.Session.EVENING, p)
        assertEquals(p, Adhkar.decode(saved, sat, Adhkar.Session.EVENING))
        assertEquals(Adhkar.Progress(), Adhkar.decode(saved, sat.plusDays(1), Adhkar.Session.EVENING))
        assertEquals(Adhkar.Progress(), Adhkar.decode(saved, sat, Adhkar.Session.MORNING))
        assertEquals(Adhkar.Progress(), Adhkar.decode("garbage", sat, Adhkar.Session.EVENING))
        assertEquals(Adhkar.Progress(), Adhkar.decode(null, sat, Adhkar.Session.EVENING))
    }

    @Test fun morningAndEveningTextsDifferWhereTheyShould() {
        val first = Adhkar.ITEMS.first { it.morning != it.evening }
        assertTrue(first.morning.startsWith("أصبحنا"))
        assertTrue(first.evening.startsWith("أمسينا"))
        assertTrue(Adhkar.ITEMS.all { it.count >= 1 })
    }

    @Test fun kahfFromThursdayMaghribToFridayMaghrib() {
        val thu = LocalDate.of(2026, 12, 10)
        val fri = thu.plusDays(1)
        assertFalse(Adhkar.isKahfTime(at(thu, 16, 0), day(thu)))
        assertTrue(Adhkar.isKahfTime(at(thu, 17, 0), day(thu)))
        assertTrue(Adhkar.isKahfTime(at(fri, 12, 0), day(fri)))
        assertFalse(Adhkar.isKahfTime(at(fri, 17, 0), day(fri)))
        assertFalse(Adhkar.isKahfTime(at(sat, 12, 0), day(sat)))
    }
}
