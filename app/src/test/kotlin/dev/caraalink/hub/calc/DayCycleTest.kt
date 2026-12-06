package dev.caraalink.hub.calc

import dev.caraalink.hub.core.HubSettings.ThemeMode
import dev.caraalink.hub.core.PrayerDay
import dev.caraalink.hub.core.PrayerName
import dev.caraalink.hub.core.PrayerTime
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZonedDateTime
import java.time.chrono.HijrahDate

/** U-TH-1: day/night around sunrise and Maghrib, Ramadan only in month 9, iftar vs suhoor. */
class DayCycleTest {
    private val cairo = ZoneId.of("Africa/Cairo")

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

    private val dec5 = LocalDate.of(2026, 12, 5)

    @Test fun dayRunsFromSunriseToMaghrib() {
        val d = day(dec5)
        assertEquals(DayCycle.Phase.NIGHT, DayCycle.phase(at(dec5, 6, 37), d))
        assertEquals(DayCycle.Phase.DAY, DayCycle.phase(at(dec5, 6, 38), d))
        assertEquals(DayCycle.Phase.DAY, DayCycle.phase(at(dec5, 16, 56), d))
        assertEquals(DayCycle.Phase.NIGHT, DayCycle.phase(at(dec5, 16, 57), d))
    }

    @Test fun withoutTimesFallsBackToSixToSix() {
        assertEquals(DayCycle.Phase.NIGHT, DayCycle.phase(at(dec5, 5, 59), null))
        assertEquals(DayCycle.Phase.DAY, DayCycle.phase(at(dec5, 6, 1), null))
        assertEquals(DayCycle.Phase.NIGHT, DayCycle.phase(at(dec5, 18, 0), null))
    }

    @Test fun fixedModesIgnoreTheClock() {
        assertEquals(DayCycle.Phase.DAY, DayCycle.phase(at(dec5, 23, 0), day(dec5), ThemeMode.DAY))
        assertEquals(DayCycle.Phase.NIGHT, DayCycle.phase(at(dec5, 12, 0), day(dec5), ThemeMode.NIGHT))
    }

    @Test fun ramadanOnlyInMonthNine() {
        assertNull(DayCycle.ramadanDay(at(dec5, 12, 0), day(dec5)))
        val first = LocalDate.from(HijrahDate.of(1448, 9, 1))
        assertEquals(1, DayCycle.ramadanDay(at(first, 12, 0), day(first)))
        val fourteenth = first.plusDays(13)
        assertEquals(14, DayCycle.ramadanDay(at(fourteenth, 12, 0), day(fourteenth)))
    }

    @Test fun ramadanStartsAtTheMaghribBefore() {
        val eve = LocalDate.from(HijrahDate.of(1448, 9, 1)).minusDays(1)
        assertNull(DayCycle.ramadanDay(at(eve, 16, 0), day(eve)))
        assertEquals(1, DayCycle.ramadanDay(at(eve, 17, 30), day(eve)))
    }

    @Test fun iftarBeforeMaghribSuhoorAfter() {
        val d = LocalDate.from(HijrahDate.of(1448, 9, 14))
        val iftar = DayCycle.ramadanCue(at(d, 16, 30), day(d))
        assertTrue(iftar is DayCycle.RamadanCue.Iftar)
        assertEquals(at(d, 16, 57), (iftar as DayCycle.RamadanCue.Iftar).at)
        val suhoor = DayCycle.ramadanCue(at(d, 22, 0), day(d))
        assertTrue(suhoor is DayCycle.RamadanCue.Suhoor)
        assertEquals(15, suhoor!!.day)
        assertEquals(at(d.plusDays(1), 5, 8), (suhoor as DayCycle.RamadanCue.Suhoor).fajr)
        val beforeFajr = DayCycle.ramadanCue(at(d, 3, 0), day(d)) as DayCycle.RamadanCue.Suhoor
        assertEquals(at(d, 5, 8), beforeFajr.fajr)
    }

    @Test fun hijriOffsetShiftsRamadan() {
        val first = LocalDate.from(HijrahDate.of(1448, 9, 1))
        assertEquals(2, DayCycle.ramadanDay(at(first, 12, 0), day(first), hijriOffsetDays = 1))
    }
}
