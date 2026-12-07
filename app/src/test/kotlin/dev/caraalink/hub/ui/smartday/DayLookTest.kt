package dev.caraalink.hub.ui.smartday

import dev.caraalink.hub.core.HubSettings
import dev.caraalink.hub.core.HubSettings.ThemeMode
import dev.caraalink.hub.core.PrayerDay
import dev.caraalink.hub.core.PrayerName
import dev.caraalink.hub.core.PrayerTime
import dev.caraalink.hub.ui.DayLook
import dev.caraalink.hub.ui.theme.HubThemes
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZonedDateTime
import java.time.chrono.HijrahDate

/** The light day theme: daylight from sunrise to Maghrib, dark at night, the switch and the manual modes. */
class DayLookTest {
    private val cairo = ZoneId.of("Africa/Cairo")
    private val dec5 = LocalDate.of(2026, 12, 5)

    private fun day(date: LocalDate) = PrayerDay(
        date,
        listOf(PrayerName.FAJR to LocalTime.of(5, 8), PrayerName.SUNRISE to LocalTime.of(6, 38), PrayerName.MAGHRIB to LocalTime.of(16, 57))
            .map { (n, t) -> PrayerTime(n, ZonedDateTime.of(date, t, cairo)) },
        136.1, "",
    )

    private fun look(h: Int, m: Int, settings: HubSettings.Values = HubSettings.Values(), date: LocalDate = dec5) =
        DayLook.of(settings, ZonedDateTime.of(date, LocalTime.of(h, m), cairo), day(date))

    @Test fun lightFromSunriseUntilMaghrib() {
        assertFalse(look(6, 37).colors.isLight)
        assertTrue(look(6, 38).colors.isLight)
        assertTrue(look(16, 56).colors.isLight)
        assertFalse(look(16, 57).colors.isLight)
    }

    @Test fun switchOffKeepsTheDarkThemeByDay() {
        val c = look(12, 0, HubSettings.Values(dayLight = false)).colors
        assertFalse(c.isLight)
        assertEquals(HubThemes.Blue, c)
    }

    @Test fun manualModesWinOverTheClock() {
        assertTrue(look(22, 0, HubSettings.Values(themeMode = ThemeMode.DAY)).colors.isLight)
        assertFalse(look(12, 0, HubSettings.Values(themeMode = ThemeMode.NIGHT)).colors.isLight)
    }

    @Test fun daylightKeepsTheChosenThemeAndItsDarkTwin() {
        val c = look(12, 0, HubSettings.Values(theme = 2)).colors
        assertEquals("purple", c.name)
        assertSame(HubThemes.Purple, c.dark)
        assertEquals(HubThemes.Purple.aaTile, c.aaTile)
    }

    @Test fun ramadanDayIsGoldDaylight() {
        val ramadan = LocalDate.from(HijrahDate.of(1448, 9, 14))
        val c = look(12, 0, date = ramadan).colors
        assertTrue(c.isLight)
        assertEquals("ramadan", c.name)
    }

    @Test fun darkLooksAreTheirOwnDarkTwin() {
        assertSame(HubThemes.Blue, HubThemes.Blue.dark)
        assertSame(HubThemes.Blue, HubThemes.daylight(HubThemes.Blue).dark)
    }
}
