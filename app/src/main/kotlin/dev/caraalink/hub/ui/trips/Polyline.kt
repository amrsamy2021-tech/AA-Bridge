package dev.caraalink.hub.ui.trips

/** A point on a recorded route. */
data class LatLon(val lat: Double, val lon: Double)

/**
 * Google's encoded polyline format (the one [dev.caraalink.hub.core.Trip.polyline] stores).
 * Bad or cut-off input returns the points decoded so far instead of throwing.
 */
object Polyline {
    fun decode(encoded: String): List<LatLon> {
        val out = ArrayList<LatLon>()
        var i = 0
        var lat = 0
        var lon = 0
        while (i < encoded.length) {
            val dLat = next(encoded, i) ?: break
            i = dLat.second
            val dLon = next(encoded, i) ?: break
            i = dLon.second
            lat += dLat.first
            lon += dLon.first
            out += LatLon(lat / 1e5, lon / 1e5)
        }
        return out
    }

    fun encode(points: List<LatLon>): String = buildString {
        var pLat = 0
        var pLon = 0
        for (p in points) {
            val lat = Math.round(p.lat * 1e5).toInt()
            val lon = Math.round(p.lon * 1e5).toInt()
            put(lat - pLat); put(lon - pLon)
            pLat = lat; pLon = lon
        }
    }

    private fun StringBuilder.put(value: Int) {
        var v = if (value < 0) (value shl 1).inv() else value shl 1
        while (v >= 0x20) {
            append(((0x20 or (v and 0x1f)) + 63).toChar())
            v = v shr 5
        }
        append((v + 63).toChar())
    }

    /** One signed value starting at [start]: (value, index after it), or null if the string ends mid-value. */
    private fun next(s: String, start: Int): Pair<Int, Int>? {
        var result = 0
        var shift = 0
        var i = start
        while (true) {
            if (i >= s.length) return null
            val b = s[i++].code - 63
            if (b < 0 || b > 0x3f + 0x20) return null
            result = result or ((b and 0x1f) shl shift)
            shift += 5
            if (b < 0x20) break
            if (shift > 30) return null
        }
        val value = if (result and 1 != 0) (result shr 1).inv() else result shr 1
        return value to i
    }

    /**
     * Fits [points] into a w x h box with [pad] around it, keeping the aspect ratio. North is up and
     * east is right, whatever the layout direction. Returns (x, y) pairs.
     */
    fun project(points: List<LatLon>, w: Float, h: Float, pad: Float): List<Pair<Float, Float>> {
        if (points.isEmpty()) return emptyList()
        val cosLat = Math.cos(Math.toRadians(points.map { it.lat }.average()))
        val xs = points.map { it.lon * cosLat }
        val ys = points.map { it.lat }
        val minX = xs.min(); val maxX = xs.max(); val minY = ys.min(); val maxY = ys.max()
        val spanX = (maxX - minX).coerceAtLeast(1e-9)
        val spanY = (maxY - minY).coerceAtLeast(1e-9)
        val scale = minOf((w - 2 * pad) / spanX, (h - 2 * pad) / spanY)
        val offX = (w - spanX * scale) / 2
        val offY = (h - spanY * scale) / 2
        return xs.indices.map { i ->
            ((offX + (xs[i] - minX) * scale).toFloat()) to ((h - offY - (ys[i] - minY) * scale).toFloat())
        }
    }
}
