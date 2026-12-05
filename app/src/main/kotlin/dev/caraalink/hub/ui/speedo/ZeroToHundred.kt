package dev.caraalink.hub.ui.speedo

/**
 * Times 0 to 100 km/h from the speeds the screen sees. Arms while the car is stopped (under 3 km/h),
 * starts the clock on the last stopped sample and reports when 100 is reached. Gives up after 30 s
 * or if the car slows back under 3 km/h first.
 */
class ZeroToHundred {
    private var stoppedAtMs: Long? = null
    var running = false
        private set

    /** Feed one sample. Returns the run time in ms when this sample completes a run, else null. */
    fun feed(speedKmh: Float, atMs: Long): Long? {
        val start = stoppedAtMs
        return when {
            speedKmh < STOPPED_KMH -> { stoppedAtMs = atMs; running = false; null }
            start == null -> null
            atMs - start > TIMEOUT_MS -> { stoppedAtMs = null; running = false; null }
            speedKmh >= TARGET_KMH -> { stoppedAtMs = null; running = false; atMs - start }
            else -> { running = true; null }
        }
    }

    companion object {
        const val STOPPED_KMH = 3f
        const val TARGET_KMH = 100f
        const val TIMEOUT_MS = 30_000L

        fun better(old: Long?, new: Long): Long = if (old == null || old <= 0 || new < old) new else old
    }
}
