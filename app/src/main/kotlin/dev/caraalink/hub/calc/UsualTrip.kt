package dev.caraalink.hub.calc

import dev.caraalink.hub.core.Trip
import dev.caraalink.hub.drive.Geo
import java.time.DayOfWeek
import java.time.Instant
import java.time.ZoneId
import java.time.ZonedDateTime
import kotlin.math.abs

/**
 * "Your usual trip" for the smart Welcome (FEATURES-v3 F3), learned only from the saved trips: where the
 * car usually goes at this time on this kind of day, and how long it usually takes. No live traffic.
 */
object UsualTrip {

    /** A learned destination. [place] says which name to show; [label] is a trip's own label when it had one. */
    data class Guess(val place: Place, val label: String?, val typicalMinutes: Int, val count: Int)

    enum class Place { HOME, WORK, OTHER }

    /** Trips ending within this distance count as the same place. */
    const val SAME_PLACE_M = 300.0
    /** Trips that started within this many minutes of the time of day count. */
    const val WINDOW_MIN = 60
    /** Fewer matching trips than this is not a habit yet. */
    const val MIN_COUNT = 3

    /** Egypt's weekend: Friday and Saturday. Work-day trips are compared with work days only. */
    fun isWeekend(d: DayOfWeek) = d == DayOfWeek.FRIDAY || d == DayOfWeek.SATURDAY

    private data class End(val trip: Trip, val lat: Double, val lon: Double, val start: ZonedDateTime)

    fun guess(trips: List<Trip>, now: ZonedDateTime, zone: ZoneId = now.zone): Guess? {
        val ends = trips.mapNotNull { t ->
            val last = Geo.decodePolyline(t.polyline).lastOrNull() ?: return@mapNotNull null
            End(t, last.first, last.second, Instant.ofEpochMilli(t.startMs).atZone(zone))
        }
        if (ends.isEmpty()) return null
        val clusters = cluster(ends)
        val home = clusters.maxByOrNull { c -> c.count { it.start.hour >= 16 || it.start.hour < 2 } }
            ?.takeIf { c -> c.count { it.start.hour >= 16 || it.start.hour < 2 } >= MIN_COUNT }
        val work = clusters.filter { it !== home }
            .maxByOrNull { c -> c.count { !isWeekend(it.start.dayOfWeek) && it.start.hour in 6..10 } }
            ?.takeIf { c -> c.count { !isWeekend(it.start.dayOfWeek) && it.start.hour in 6..10 } >= MIN_COUNT }

        val nowMin = now.hour * 60 + now.minute
        val weekend = isWeekend(now.dayOfWeek)
        val best = clusters.map { c ->
            c.filter { e ->
                isWeekend(e.start.dayOfWeek) == weekend && circularMinutes(e.start.hour * 60 + e.start.minute, nowMin) <= WINDOW_MIN
            }
        }.maxByOrNull { it.size }?.takeIf { it.size >= MIN_COUNT } ?: return null

        val cluster = clusters.first { c -> c.contains(best.first()) }
        val place = when {
            cluster === home -> Place.HOME
            cluster === work -> Place.WORK
            else -> Place.OTHER
        }
        val minutes = best.map { ((it.trip.endMs - it.trip.startMs) / 60_000).toInt() }.sorted()
        val label = best.mapNotNull { it.trip.endLabel }.groupingBy { it }.eachCount().maxByOrNull { it.value }?.key
        return Guess(place, label, minutes[minutes.size / 2], best.size)
    }

    /** Greedy clustering by end point: each end joins the first cluster whose first end is close enough. */
    private fun cluster(ends: List<End>): List<List<End>> {
        val out = mutableListOf<MutableList<End>>()
        for (e in ends.sortedBy { it.trip.startMs }) {
            val c = out.firstOrNull { Geo.distanceM(it[0].lat, it[0].lon, e.lat, e.lon) <= SAME_PLACE_M }
            if (c != null) c += e else out += mutableListOf(e)
        }
        return out
    }

    /** Distance between two times of day in minutes, across midnight (23:50 and 00:10 are 20 apart). */
    fun circularMinutes(a: Int, b: Int): Int {
        val d = abs(a - b) % (24 * 60)
        return minOf(d, 24 * 60 - d)
    }
}
