package dev.caraalink.hub.travel

import dev.caraalink.hub.drive.Geo
import kotlin.math.cos
import kotlin.math.hypot

/** Where a point falls on a route: distance along it from the start, and distance off the line. */
data class RoutePosition(val alongM: Double, val offsetM: Double)

/** Geometry helpers for [Route]. Flat-earth maths per segment: fine for segments of a few km. */
object RouteMath {
    private const val M_PER_DEG = 111_320.0

    fun cumulative(points: List<GeoPoint>): DoubleArray {
        val out = DoubleArray(points.size)
        for (i in 1 until points.size) out[i] = out[i - 1] + distanceM(points[i - 1], points[i])
        return out
    }

    fun distanceM(a: GeoPoint, b: GeoPoint): Double = Geo.distanceM(a.lat, a.lon, b.lat, b.lon)

    /**
     * Nearest point of [route] to [p]. [aheadOfM] skips segments that end more than 2 km before it, so a road
     * that comes back near itself (a U-turn, a loop) never snaps the car backwards.
     */
    fun project(route: Route, p: GeoPoint, aheadOfM: Double = 0.0): RoutePosition {
        val pts = route.points
        val cum = route.cumulativeM
        var best = RoutePosition(0.0, Double.MAX_VALUE)
        val from = (aheadOfM - 2_000).coerceAtLeast(0.0)
        for (i in 0 until pts.lastIndex) {
            if (cum[i + 1] < from) continue
            val a = pts[i]
            val b = pts[i + 1]
            val k = cos(Math.toRadians(a.lat))
            val bx = (b.lon - a.lon) * k * M_PER_DEG
            val by = (b.lat - a.lat) * M_PER_DEG
            val px = (p.lon - a.lon) * k * M_PER_DEG
            val py = (p.lat - a.lat) * M_PER_DEG
            val len2 = bx * bx + by * by
            val t = if (len2 == 0.0) 0.0 else ((px * bx + py * by) / len2).coerceIn(0.0, 1.0)
            val off = hypot(px - t * bx, py - t * by)
            if (off < best.offsetM) best = RoutePosition(cum[i] + t * (cum[i + 1] - cum[i]), off)
        }
        return best
    }

    /** The point [alongM] metres from the start (clamped to the route). */
    fun pointAt(route: Route, alongM: Double): GeoPoint {
        val cum = route.cumulativeM
        val d = alongM.coerceIn(0.0, cum.last())
        var i = cum.binarySearch(d).let { if (it >= 0) it else -it - 2 }.coerceIn(0, cum.lastIndex - 1)
        while (i < cum.lastIndex - 1 && cum[i + 1] < d) i++
        val seg = cum[i + 1] - cum[i]
        val t = if (seg <= 0) 0.0 else (d - cum[i]) / seg
        val a = route.points[i]
        val b = route.points[i + 1]
        return GeoPoint(a.lat + (b.lat - a.lat) * t, a.lon + (b.lon - a.lon) * t)
    }

    /** Points every [stepM] along the route, both ends included. Used for the Overpass corridor and drawing. */
    fun sample(route: Route, stepM: Double): List<GeoPoint> {
        val total = route.geometryM
        if (total <= stepM) return listOf(route.start, route.end)
        val n = (total / stepM).toInt()
        return (0..n).map { pointAt(route, it * stepM) } + route.end
    }

    /**
     * A straight-line stand-in when no router answers: points every ~5 km, length times [detour]
     * (roads are longer than the crow flies), driven at [speedMps].
     */
    fun straightLine(
        from: GeoPoint, to: GeoPoint,
        detour: Double = TravelMath.STRAIGHT_DETOUR, speedMps: Double = TravelMath.DEFAULT_SPEED_MPS,
    ): Route {
        val crow = distanceM(from, to)
        val n = (crow / 5_000).toInt().coerceIn(1, 400)
        val pts = (0..n).map { k ->
            val t = k.toDouble() / n
            GeoPoint(from.lat + (to.lat - from.lat) * t, from.lon + (to.lon - from.lon) * t)
        }
        val length = crow * detour
        return Route(pts, RouteKind.STRAIGHT, length / speedMps, lengthM = length)
    }

    /** Road distance for a geometry distance: equal for a road route, scaled for a straight-line one. */
    fun roadM(route: Route, geometryM: Double): Double =
        if (route.geometryM <= 0) 0.0 else geometryM * route.lengthM / route.geometryM
}
