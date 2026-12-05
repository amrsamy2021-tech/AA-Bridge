package dev.caraalink.hub.drive

import kotlin.math.asin
import kotlin.math.cos
import kotlin.math.roundToLong
import kotlin.math.sin
import kotlin.math.sqrt

/** Distance and route-encoding helpers shared by the drive engine and the trip screens. */
object Geo {
    private const val EARTH_RADIUS_M = 6_371_008.8

    /** Great-circle distance in metres. */
    fun distanceM(lat1: Double, lon1: Double, lat2: Double, lon2: Double): Double {
        val p1 = Math.toRadians(lat1)
        val p2 = Math.toRadians(lat2)
        val dp = p2 - p1
        val dl = Math.toRadians(lon2 - lon1)
        val h = sin(dp / 2).let { it * it } + cos(p1) * cos(p2) * sin(dl / 2).let { it * it }
        return 2 * EARTH_RADIUS_M * asin(sqrt(h.coerceIn(0.0, 1.0)))
    }

    fun distanceM(a: GpsFix, b: GpsFix): Double = distanceM(a.lat, a.lon, b.lat, b.lon)

    /** Google's encoded polyline format (precision 1e-5), the same string Google Maps and Trip.polyline use. */
    fun encodePolyline(points: List<Pair<Double, Double>>): String {
        val out = StringBuilder()
        var lastLat = 0L
        var lastLon = 0L
        for ((lat, lon) in points) {
            val la = (lat * 1e5).roundToLong()
            val lo = (lon * 1e5).roundToLong()
            encodeValue(la - lastLat, out)
            encodeValue(lo - lastLon, out)
            lastLat = la
            lastLon = lo
        }
        return out.toString()
    }

    fun decodePolyline(encoded: String): List<Pair<Double, Double>> {
        val points = ArrayList<Pair<Double, Double>>()
        var i = 0
        var lat = 0L
        var lon = 0L
        while (i < encoded.length) {
            val (dLat, n1) = decodeValue(encoded, i) ?: break
            val (dLon, n2) = decodeValue(encoded, n1) ?: break
            i = n2
            lat += dLat
            lon += dLon
            points += lat / 1e5 to lon / 1e5
        }
        return points
    }

    private fun encodeValue(value: Long, out: StringBuilder) {
        var v = if (value < 0) (value shl 1).inv() else value shl 1
        while (v >= 0x20) {
            out.append(((0x20 or (v and 0x1f).toInt()) + 63).toChar())
            v = v shr 5
        }
        out.append((v + 63).toInt().toChar())
    }

    private fun decodeValue(s: String, start: Int): Pair<Long, Int>? {
        var result = 0L
        var shift = 0
        var i = start
        while (true) {
            if (i >= s.length) return null
            val b = s[i++].code - 63
            result = result or ((b and 0x1f).toLong() shl shift)
            shift += 5
            if (b < 0x20) break
        }
        val value = if (result and 1L != 0L) (result shr 1).inv() else result shr 1
        return value to i
    }
}
