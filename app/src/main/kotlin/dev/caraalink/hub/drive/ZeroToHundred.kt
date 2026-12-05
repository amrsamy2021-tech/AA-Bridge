package dev.caraalink.hub.drive

/**
 * 0–100 km/h timer (U-DR-6). Starts at the last sample at rest, ends where the speed crosses 100,
 * interpolated between the two 1 Hz samples around it so the result is good to a tenth of a second.
 * A run that slows down before reaching 100 is dropped.
 */
class ZeroToHundred(private val restKmh: Float = 1f, private val targetKmh: Float = 100f) {
    var lastSec: Float? = null
        private set
    var bestSec: Float? = null

    private var restAtMs: Long? = null
    private var prevKmh = 0f
    private var prevMs = 0L
    private var running = false

    /** Returns the new time in seconds when a run just finished. */
    fun update(speedKmh: Float, atMs: Long): Float? {
        var result: Float? = null
        when {
            speedKmh <= restKmh -> {
                restAtMs = atMs
                running = true
            }
            running && speedKmh < prevKmh - 2f -> running = false
            running && speedKmh >= targetKmh && prevKmh < targetKmh -> {
                val start = restAtMs
                if (start != null) {
                    val frac = if (speedKmh > prevKmh) (targetKmh - prevKmh) / (speedKmh - prevKmh) else 1f
                    // Relative times: epoch millis do not fit a Float.
                    val crossMs = (prevMs - start) + (atMs - prevMs) * frac.toDouble()
                    val sec = (crossMs / 1000.0).toFloat()
                    if (sec in 2f..60f) {
                        lastSec = sec
                        bestSec = bestSec?.let { minOf(it, sec) } ?: sec
                        result = sec
                    }
                }
                running = false
            }
        }
        prevKmh = speedKmh
        prevMs = atMs
        return result
    }
}
