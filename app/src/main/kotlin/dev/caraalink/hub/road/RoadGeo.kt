package dev.caraalink.hub.road

import dev.caraalink.hub.drive.Geo
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin

/** Headings and short-range geometry for the road engine. Distances under a few km, so a flat projection is fine. */
object RoadGeo {
    private const val M_PER_DEG_LAT = 111_320.0

    /** Initial great-circle bearing from 1 to 2, 0..360 (0 = north). */
    fun bearingDeg(lat1: Double, lon1: Double, lat2: Double, lon2: Double): Float {
        val p1 = Math.toRadians(lat1)
        val p2 = Math.toRadians(lat2)
        val dl = Math.toRadians(lon2 - lon1)
        val y = sin(dl) * cos(p2)
        val x = cos(p1) * sin(p2) - sin(p1) * cos(p2) * cos(dl)
        return normalize(Math.toDegrees(atan2(y, x)).toFloat())
    }

    /** Smallest angle between two headings, 0..180. */
    fun angleDiff(a: Float, b: Float): Float {
        val d = abs(normalize(a) - normalize(b)) % 360f
        return if (d > 180f) 360f - d else d
    }

    fun normalize(deg: Float): Float = ((deg % 360f) + 360f) % 360f

    fun distanceM(lat1: Double, lon1: Double, lat2: Double, lon2: Double): Double = Geo.distanceM(lat1, lon1, lat2, lon2)

    /** Where the point is relative to segment a→b: distance to it and the segment's heading. */
    data class SegmentHit(val distanceM: Double, val headingDeg: Float)

    fun toSegment(lat: Double, lon: Double, aLat: Double, aLon: Double, bLat: Double, bLon: Double): SegmentHit {
        val kx = M_PER_DEG_LAT * cos(Math.toRadians(lat))
        val ax = (aLon - lon) * kx
        val ay = (aLat - lat) * M_PER_DEG_LAT
        val bx = (bLon - lon) * kx
        val by = (bLat - lat) * M_PER_DEG_LAT
        val dx = bx - ax
        val dy = by - ay
        val len2 = dx * dx + dy * dy
        val t = if (len2 == 0.0) 0.0 else (-(ax * dx + ay * dy) / len2).coerceIn(0.0, 1.0)
        val px = ax + t * dx
        val py = ay + t * dy
        val heading = normalize(Math.toDegrees(atan2(dx, dy)).toFloat())
        return SegmentHit(hypot(px, py), heading)
    }

    /** A point [distanceM] away from (lat, lon) along [bearingDeg]; for tests and fixtures. */
    fun offset(lat: Double, lon: Double, bearingDeg: Double, distanceM: Double): Pair<Double, Double> {
        val b = Math.toRadians(bearingDeg)
        val dLat = distanceM * cos(b) / M_PER_DEG_LAT
        val dLon = distanceM * sin(b) / (M_PER_DEG_LAT * cos(Math.toRadians(lat)))
        return (lat + dLat) to (lon + dLon)
    }
}
