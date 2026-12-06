package dev.caraalink.hub.report

import dev.caraalink.hub.core.DriveEvent
import dev.caraalink.hub.core.DriveEventKind
import dev.caraalink.hub.core.FuelFill
import dev.caraalink.hub.core.Trip
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.YearMonth
import java.time.ZoneId
import java.time.temporal.TemporalAdjusters

/** One month of driving, as the report screen and the shared picture show it (FEATURES-v3 F6). */
data class MonthReport(
    val month: YearMonth,
    val km: Float,
    val drivingMin: Float,
    val trips: Int,
    val litersPer100: Float?,
    val hardBrakes: Int,
    val hardAccels: Int,
    val overLimitPercent: Float,
    val lateStints: Int,
    val score: DrivingScore.Result?,
    /** Last month's score, for "+4 over October". */
    val previousScore: Int?,
    val badges: List<Badge>,
) {
    val avgKmh: Float? get() = if (drivingMin >= 1f) km / (drivingMin / 60f) else null
}

enum class BadgeKind { KM_1000, NIGHT_DRIVER, SAVER, ROAD_TRIP, SMOOTH }

/** A badge and how close the month got to it (0..1). */
data class Badge(val kind: BadgeKind, val progress: Float) {
    val earned: Boolean get() = progress >= 1f
}

/** The week's challenge: [goal] trips without a hard brake, counted from Saturday (the Egyptian week). */
data class Challenge(val done: Int, val goal: Int = 5) {
    val complete: Boolean get() = done >= goal
}

object MonthReports {
    private const val LATE_MIN = 45L
    private const val NIGHT_TRIPS = 5
    private const val ROAD_TRIP_KM = 150f
    private const val SMOOTH_KM = 100f
    private const val MIN_FUEL_KM = 100f

    /**
     * @param overallLitersPer100 consumption over the whole fill log, which the month's figure is compared with
     */
    fun build(
        month: YearMonth,
        zone: ZoneId,
        trips: List<Trip>,
        fills: List<FuelFill>,
        events: List<DriveEvent>,
        overallLitersPer100: Float?,
    ): MonthReport {
        val own = stats(month, zone, trips, fills, events)
        val prev = stats(month.minusMonths(1), zone, trips, fills, events)
        val badges = listOf(
            Badge(BadgeKind.KM_1000, own.km / 1000f),
            Badge(BadgeKind.NIGHT_DRIVER, own.nightTrips / NIGHT_TRIPS.toFloat()),
            Badge(BadgeKind.SAVER, if (own.l100 != null && overallLitersPer100 != null && own.l100 <= overallLitersPer100) 1f else 0f),
            Badge(BadgeKind.ROAD_TRIP, own.longestKm / ROAD_TRIP_KM),
            Badge(BadgeKind.SMOOTH, if (own.brakes == 0) own.km / SMOOTH_KM else 0f),
        ).map { it.copy(progress = it.progress.coerceIn(0f, 1f)) }
        return MonthReport(
            month = month, km = own.km, drivingMin = own.drivingSec / 60f, trips = own.trips, litersPer100 = own.l100,
            hardBrakes = own.brakes, hardAccels = own.accels,
            overLimitPercent = if (own.drivingSec > 0f) own.overSec / own.drivingSec * 100f else 0f,
            lateStints = own.late, score = own.score, previousScore = prev.score?.score, badges = badges,
        )
    }

    /** The months that have at least one trip, newest first. */
    fun months(trips: List<Trip>, zone: ZoneId): List<YearMonth> =
        trips.map { YearMonth.from(Instant.ofEpochMilli(it.startMs).atZone(zone)) }.distinct().sortedDescending()

    fun weekChallenge(today: LocalDate, zone: ZoneId, trips: List<Trip>, events: List<DriveEvent>): Challenge {
        val from = today.with(TemporalAdjusters.previousOrSame(DayOfWeek.SATURDAY)).atStartOfDay(zone).toInstant().toEpochMilli()
        val brakes = events.filter { it.kind == DriveEventKind.HARD_BRAKE && it.atMs >= from }.map { it.atMs }
        val clean = trips.filter { it.startMs >= from && it.km >= 1f }.count { t -> brakes.none { it in t.startMs..t.endMs } }
        return Challenge(clean)
    }

    /** Minutes of [trip] that fall between 00:00 and 05:00 local time (a trip can cross midnight). */
    fun lateMinutes(trip: Trip, zone: ZoneId): Long {
        val start = Instant.ofEpochMilli(trip.startMs).atZone(zone)
        val end = Instant.ofEpochMilli(trip.endMs).atZone(zone)
        var total = 0L
        var day = start.toLocalDate()
        while (!day.isAfter(end.toLocalDate())) {
            val a = maxOf(start, day.atStartOfDay(zone))
            val b = minOf(end, day.atTime(LocalTime.of(5, 0)).atZone(zone))
            if (b.isAfter(a)) total += java.time.Duration.between(a, b).toMinutes()
            day = day.plusDays(1)
        }
        return total
    }

    private class Stats(
        val km: Float, val drivingSec: Float, val trips: Int, val l100: Float?, val brakes: Int, val accels: Int,
        val overSec: Float, val late: Int, val nightTrips: Int, val longestKm: Float, val score: DrivingScore.Result?,
    )

    private fun stats(month: YearMonth, zone: ZoneId, trips: List<Trip>, fills: List<FuelFill>, events: List<DriveEvent>): Stats {
        fun inMonth(ms: Long) = YearMonth.from(Instant.ofEpochMilli(ms).atZone(zone)) == month
        val own = trips.filter { inMonth(it.startMs) }
        val km = own.sumOf { it.km.toDouble() }.toFloat()
        val sec = own.sumOf { (it.endMs - it.startMs).coerceAtLeast(0) / 1000.0 }.toFloat()
        val ev = events.filter { inMonth(it.atMs) }
        val liters = fills.filter { inMonth(it.atMs) }.sumOf { it.liters.toDouble() }.toFloat()
        val brakes = ev.count { it.kind == DriveEventKind.HARD_BRAKE }
        val accels = ev.count { it.kind == DriveEventKind.HARD_ACCEL }
        val over = ev.filter { it.kind == DriveEventKind.OVER_LIMIT }.sumOf { it.value.toDouble() }.toFloat()
        val late = own.count { lateMinutes(it, zone) >= LATE_MIN }
        val night = own.count {
            val h = Instant.ofEpochMilli(it.startMs).atZone(zone).hour
            h >= 19 || h < 5
        }
        val score = DrivingScore.of(DrivingScore.Input(km, sec, brakes, accels, over, late))
        return Stats(
            km, sec, own.size, if (km >= MIN_FUEL_KM && liters > 0f) liters / km * 100f else null,
            brakes, accels, over, late, night, own.maxOfOrNull { it.km } ?: 0f, score,
        )
    }
}
