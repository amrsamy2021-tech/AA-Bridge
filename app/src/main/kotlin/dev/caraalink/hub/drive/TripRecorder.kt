package dev.caraalink.hub.drive

import dev.caraalink.hub.core.Trip

/**
 * Accumulates one trip at a time. Starts on link up or on the first movement after the last trip ended;
 * ends on unplug or after [parkedEndsTripMs] parked (the end time is when the car stopped). U-DR-7.
 */
class TripRecorder(
    private val minKmToSave: Float = 0.2f,
    private val polylineStepM: Double = 30.0,
    private val maxPolylinePoints: Int = 2_000,
) {
    var active = false
        private set
    var startMs = 0L
        private set
    var km = 0f
        private set
    var maxKmh = 0f
        private set
    private var lastAtMs = 0L
    private val points = ArrayList<Pair<Double, Double>>()

    fun begin(atMs: Long) {
        active = true
        startMs = atMs
        lastAtMs = atMs
        km = 0f
        maxKmh = 0f
        points.clear()
    }

    fun add(accepted: SpeedFilter.Accepted) {
        if (!active) return
        km += (accepted.addedM / 1000.0).toFloat()
        maxKmh = maxOf(maxKmh, accepted.speedKmh)
        lastAtMs = accepted.fix.timeMs
        val p = accepted.fix.lat to accepted.fix.lon
        val last = points.lastOrNull()
        if (last == null || Geo.distanceM(last.first, last.second, p.first, p.second) >= polylineStepM) {
            points += p
            if (points.size > maxPolylinePoints) {
                val kept = points.filterIndexed { i, _ -> i % 2 == 0 || i == points.lastIndex }
                points.clear()
                points.addAll(kept)
            }
        }
    }

    fun minutes(nowMs: Long): Float = if (active) (nowMs - startMs) / 60_000f else 0f

    /**
     * Closes the trip. Returns it (id 0, for the repository to number) unless it was too short to keep.
     * [litersPer100] null leaves the cost empty.
     */
    fun finish(endMs: Long, litersPer100: Float?, priceEgpPerL: Float): Trip? {
        if (!active) return null
        active = false
        if (km < minKmToSave) return null
        val end = maxOf(endMs, startMs + 1)
        val hours = (end - startMs) / 3_600_000f
        val cost = litersPer100?.let { km * it / 100f * priceEgpPerL }
        return Trip(
            id = 0, startMs = startMs, endMs = end, km = km, maxKmh = maxKmh,
            avgKmh = if (hours > 0f) km / hours else 0f, costEgp = cost,
            startLabel = null, endLabel = null, polyline = Geo.encodePolyline(points),
        )
    }
}
