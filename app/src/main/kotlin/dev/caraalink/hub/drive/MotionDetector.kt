package dev.caraalink.hub.drive

/**
 * Moving/parked with hysteresis (U-DR-2): moving once speed stays above [moveKmh] for [moveAfterMs];
 * parked once it stays below [parkKmh] for [parkAfterMs]. A red light is shorter than that, so no flapping.
 * Only real fixes feed it: losing the signal (a tunnel) never parks the car.
 */
class MotionDetector(
    private val moveKmh: Float = 8f,
    private val moveAfterMs: Long = 3_000,
    private val parkKmh: Float = 3f,
    private val parkAfterMs: Long = 20_000,
) {
    var moving = false
        private set

    /** When the car came to rest, or null while moving. Before any data, the time of [reset]. */
    var parkedSinceMs: Long? = null
        private set

    private var fastSinceMs: Long? = null
    private var slowSinceMs: Long? = null

    fun reset(nowMs: Long) {
        moving = false
        parkedSinceMs = nowMs
        fastSinceMs = null
        slowSinceMs = null
    }

    /** Returns true when [moving] changed. */
    fun update(speedKmh: Float, atMs: Long): Boolean {
        if (speedKmh > moveKmh) {
            if (fastSinceMs == null) fastSinceMs = atMs
        } else {
            fastSinceMs = null
        }
        if (speedKmh < parkKmh) {
            if (slowSinceMs == null) slowSinceMs = atMs
        } else {
            slowSinceMs = null
        }
        if (!moving) {
            val since = fastSinceMs
            if (since != null && atMs - since >= moveAfterMs) {
                moving = true
                parkedSinceMs = null
                return true
            }
        } else {
            val since = slowSinceMs
            if (since != null && atMs - since >= parkAfterMs) {
                moving = false
                parkedSinceMs = since
                return true
            }
        }
        return false
    }
}
