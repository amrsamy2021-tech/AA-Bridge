package dev.caraalink.hub.calc

import dev.caraalink.hub.core.Trip
import dev.caraalink.hub.drive.Geo
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZonedDateTime

/** Smart Welcome's usual trip (FEATURES-v3 F3): learned from saved trips only, by time of day and kind of day. */
class UsualTripTest {
    private val cairo = ZoneId.of("Africa/Cairo")
    private val home = 30.0000 to 31.2000
    private val work = 30.0500 to 31.3000

    /** Sun 29 Nov .. Thu 3 Dec 2026: an Egyptian work week. */
    private val workDays = (0L..4L).map { LocalDate.of(2026, 11, 29).plusDays(it) }

    private var nextId = 1L
    private fun trip(date: LocalDate, start: LocalTime, minutes: Int, from: Pair<Double, Double>, to: Pair<Double, Double>, label: String? = null): Trip {
        val s = ZonedDateTime.of(date, start, cairo).toInstant().toEpochMilli()
        return Trip(nextId++, s, s + minutes * 60_000L, 12f, 80f, 40f, null, null, label, Geo.encodePolyline(listOf(from, to)))
    }

    private val week: List<Trip> =
        workDays.zip(listOf(30, 34, 36, 40, 33)).map { (d, m) -> trip(d, LocalTime.of(8, 0), m, home, work) } +
            workDays.take(4).map { d -> trip(d, LocalTime.of(17, 0), 45, work, home) }

    private fun at(date: LocalDate, h: Int, m: Int) = ZonedDateTime.of(date, LocalTime.of(h, m), cairo)
    private val sunday = LocalDate.of(2026, 12, 6)

    @Test fun morningOnAWorkDayIsWork() {
        val g = UsualTrip.guess(week, at(sunday, 8, 10))!!
        assertEquals(UsualTrip.Place.WORK, g.place)
        assertEquals(34, g.typicalMinutes)
        assertEquals(5, g.count)
    }

    @Test fun eveningIsHome() {
        val g = UsualTrip.guess(week, at(sunday, 17, 20))!!
        assertEquals(UsualTrip.Place.HOME, g.place)
        assertEquals(45, g.typicalMinutes)
    }

    @Test fun weekendHasNoHabitYet() {
        assertNull(UsualTrip.guess(week, at(LocalDate.of(2026, 12, 4), 8, 10)))
    }

    @Test fun middayHasNoHabit() {
        assertNull(UsualTrip.guess(week, at(sunday, 12, 30)))
    }

    @Test fun tooFewTripsIsNoHabit() {
        assertNull(UsualTrip.guess(week.take(2), at(sunday, 8, 10)))
        assertNull(UsualTrip.guess(emptyList(), at(sunday, 8, 10)))
    }

    @Test fun aTripLabelWins() {
        val labelled = workDays.map { d -> trip(d, LocalTime.of(8, 0), 30, home, work, label = "المكتب") }
        assertEquals("المكتب", UsualTrip.guess(labelled, at(sunday, 8, 0))!!.label)
    }

    @Test fun timeOfDayWrapsAroundMidnight() {
        assertEquals(20, UsualTrip.circularMinutes(23 * 60 + 50, 10))
        assertEquals(0, UsualTrip.circularMinutes(600, 600))
    }
}
