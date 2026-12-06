package dev.caraalink.hub.ui.travel

import dev.caraalink.hub.travel.GeoPoint
import kotlin.math.cos

/**
 * Fits route points into a box keeping their shape: flat projection scaled by cos(latitude), north up,
 * centred, [pad] px margin. Plain Kotlin so it is unit tested.
 */
class RouteFit private constructor(val points: List<GeoPoint>, private val k: Double) {
    private val minX = points.minOf { it.lon * k }
    private val maxX = points.maxOf { it.lon * k }
    private val minY = points.minOf { -it.lat }
    private val maxY = points.maxOf { -it.lat }

    fun xy(p: GeoPoint, width: Float, height: Float, pad: Float): Pair<Float, Float> {
        val w = (maxX - minX).coerceAtLeast(1e-6)
        val h = (maxY - minY).coerceAtLeast(1e-6)
        val scale = minOf((width - 2 * pad) / w, (height - 2 * pad) / h)
        val ox = (width - w * scale) / 2
        val oy = (height - h * scale) / 2
        return (ox + (p.lon * k - minX) * scale).toFloat() to (oy + (-p.lat - minY) * scale).toFloat()
    }

    companion object {
        fun of(points: List<GeoPoint>): RouteFit? {
            if (points.size < 2) return null
            val midLat = (points.minOf { it.lat } + points.maxOf { it.lat }) / 2
            return RouteFit(points, cos(Math.toRadians(midLat)))
        }
    }
}
