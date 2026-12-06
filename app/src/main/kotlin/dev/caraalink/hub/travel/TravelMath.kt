package dev.caraalink.hub.travel

import kotlin.math.roundToInt

/** A fuel fill as travel mode needs it (no grade, no price). */
data class FillRecord(val atMs: Long, val liters: Float, val full: Boolean)

/** A finished trip as travel mode needs it: when it started and how far it went (GPS km). */
data class TripRecord(val startMs: Long, val km: Float)

/** Litres per 100 km used for the plan, and whether it came from the user's own fuel log. */
data class Consumption(val litersPer100: Float, val fromLog: Boolean)

/** Fuel, time and stop maths for travel mode (U-TR-1). Pure functions only. */
object TravelMath {
    /** Typical Egyptian intercity cruise, used when there is no router time: 85 km/h. */
    const val DEFAULT_SPEED_MPS = 85 / 3.6
    /** Roads are about this much longer than the straight line between two cities. */
    const val STRAIGHT_DETOUR = 1.25
    /** Continuous driving before a rest is due (same rule as the fatigue alert, F10). */
    const val REST_EVERY_MIN = 120
    /** A stop closer than this is behind us or being passed: skip it. */
    const val PASSING_M = 400.0
    /** Own trip speed counts once the car has driven this far on this trip. */
    private const val OWN_SPEED_MIN_KM = 10f
    private const val OWN_SPEED_MIN_MIN = 15f

    /** The user's log when it has a value, else their setting. */
    fun consumption(fromLog: Float?, fallback: Float): Consumption =
        if (fromLog != null && fromLog in 3f..30f) Consumption(fromLog, true) else Consumption(fallback, false)

    fun litersFor(km: Double, litersPer100: Float): Double = km * litersPer100 / 100.0

    fun cost(liters: Double, egpPerL: Float): Double = liters * egpPerL

    /**
     * Litres in the tank now, worked out from the fuel log (no fuel sensor): full at the last full fill,
     * plus partial fills after it, minus what the km driven since then burned. Km since then = GPS km of
     * the trips that started after that fill plus [currentTripKm]. Null without a full fill.
     */
    fun tankLiters(
        fills: List<FillRecord>, trips: List<TripRecord>, currentTripKm: Float,
        capacityL: Float, litersPer100: Float,
    ): Double? {
        val lastFull = fills.filter { it.full }.maxByOrNull { it.atMs } ?: return null
        val topUps = fills.filter { !it.full && it.atMs > lastFull.atMs }.sumOf { it.liters.toDouble() }
        val km = trips.filter { it.startMs > lastFull.atMs }.sumOf { it.km.toDouble() } + currentTripKm
        return (capacityL + topUps - litersFor(km, litersPer100)).coerceIn(0.0, capacityL.toDouble())
    }

    fun percent(liters: Double, capacityL: Float): Int =
        if (capacityL <= 0f) 0 else (liters / capacityL * 100).roundToInt().coerceIn(0, 100)

    /**
     * Speed for the time still to go: the router's speed, blended half and half with this trip's own
     * average once there is enough of it (the driver's habits and the traffic of the day).
     */
    fun speedMps(routeMps: Double, tripKm: Float, tripMinutes: Float): Double {
        if (tripKm < OWN_SPEED_MIN_KM || tripMinutes < OWN_SPEED_MIN_MIN) return routeMps
        val own = tripKm * 1000.0 / (tripMinutes * 60.0)
        return (routeMps + own.coerceIn(routeMps * 0.6, routeMps * 1.3)) / 2
    }

    fun minutes(distanceM: Double, speedMps: Double): Int =
        if (speedMps <= 0) 0 else (distanceM / speedMps / 60).roundToInt()

    /**
     * Which fuel station to tell the driver about. With a known tank: the last station reachable with at
     * least [reservePercent] left, marked [StopAdvice.due] when the tank would drop under the reserve before
     * the destination; when even the next one is below the reserve, that next one, due. Without a tank: the
     * next station, not due.
     */
    fun fuelAdvice(
        stops: List<RouteStop>, hereM: Double, remainingM: Double, speedMps: Double,
        tankL: Double?, capacityL: Float, litersPer100: Float, reservePercent: Int,
    ): StopAdvice? {
        val ahead = stops.filter { it.kind == StopKind.FUEL && it.alongM - hereM > PASSING_M && it.alongM - hereM <= remainingM }
        if (ahead.isEmpty()) return null
        fun tankAt(s: RouteStop): Double? = tankL?.let { it - litersFor((s.alongM - hereM) / 1000, litersPer100) }
        fun advice(s: RouteStop, due: Boolean) = StopAdvice(
            s, s.alongM - hereM, minutes(s.alongM - hereM, speedMps),
            tankAt(s)?.let { percent(it.coerceAtLeast(0.0), capacityL) }, due,
        )
        if (tankL == null) return advice(ahead.first(), due = false)
        val reserveL = capacityL * reservePercent / 100.0
        val atArrival = tankL - litersFor(remainingM / 1000, litersPer100)
        if (atArrival >= reserveL) return advice(ahead.first(), due = false)
        val reachable = ahead.lastOrNull { tankAt(it)!! >= reserveL }
        return advice(reachable ?: ahead.first(), due = true)
    }

    /**
     * Which rest stop to suggest: the last one reached before [REST_EVERY_MIN] of driving (20 min of slack),
     * due when that time is under 30 min away. Rest areas and cafes first; a fuel station (they have a cafe
     * on Egyptian highways) only when there is none.
     */
    fun restAdvice(stops: List<RouteStop>, hereM: Double, remainingM: Double, speedMps: Double, drivenMin: Float): StopAdvice? {
        val leftMin = (REST_EVERY_MIN - drivenMin).coerceAtLeast(0f)
        fun pick(kind: StopKind): StopAdvice? {
            val ahead = stops.filter { it.kind == kind && it.alongM - hereM > PASSING_M && it.alongM - hereM < remainingM - PASSING_M }
                .map { it to minutes(it.alongM - hereM, speedMps) }
            if (ahead.isEmpty()) return null
            val (s, m) = ahead.lastOrNull { it.second <= leftMin + 20 } ?: ahead.first()
            return StopAdvice(s, s.alongM - hereM, m, due = leftMin <= 30)
        }
        return pick(StopKind.REST) ?: pick(StopKind.FUEL)
    }

    /** Cameras still ahead on the route. */
    fun camerasAhead(stops: List<RouteStop>, hereM: Double): Int =
        stops.count { it.kind == StopKind.CAMERA && it.alongM > hereM + 50 }

    /**
     * Where to ask for the weather: here, then evenly spaced, the destination last ([count] places in all),
     * each with the minutes until the car gets there.
     */
    fun weatherPoints(route: Route, hereGeomM: Double, speedMps: Double, count: Int = 4): List<Pair<Double, Int>> {
        val left = (route.geometryM - hereGeomM).coerceAtLeast(0.0)
        if (count < 2 || left < 1_000) return listOf(route.geometryM to 0)
        return (0 until count).map { k ->
            val along = hereGeomM + left * k / (count - 1)
            along to minutes(RouteMath.roadM(route, along - hereGeomM), speedMps)
        }
    }

    /** The bundled place within [withinM] of [p], for a short label, else null. */
    fun nearestPlace(p: GeoPoint, places: List<Place>, withinM: Double = 30_000.0): Place? =
        places.map { it to RouteMath.distanceM(it.point, p) }.filter { it.second <= withinM }.minByOrNull { it.second }?.first
}
