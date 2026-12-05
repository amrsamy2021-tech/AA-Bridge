package dev.caraalink.hub.drive

/**
 * Turns raw fixes into trustworthy speed and distance.
 *
 * - Drops fixes less accurate than [maxAccuracyM] and fixes that would need more than [maxJumpKmh] to reach
 *   from the last good one (U-DR-3). After [resyncAfter] such jumps in a row that agree with each other, the
 *   old anchor is taken to be the bad one and the filter follows the new position without adding distance.
 * - Distance is the integral of the phone's Doppler speed between close fixes, which GPS noise at a red light
 *   cannot inflate. Across a gap (tunnel, U-DR-4) it falls back to the straight line, only if plausible.
 */
class SpeedFilter(
    private val maxAccuracyM: Float = 30f,
    private val maxJumpKmh: Float = 200f,
    private val maxGapForSpeedIntegralMs: Long = 3_000,
    private val resyncAfter: Int = 5,
) {
    /** What a fix contributed, or null when it was rejected. */
    data class Accepted(val fix: GpsFix, val speedKmh: Float, val addedM: Double, val bearingDeg: Float?)

    var lastGood: GpsFix? = null
        private set
    private var lastSpeedMps: Float = 0f
    private var jumpRun: MutableList<GpsFix> = ArrayList()

    fun reset() {
        lastGood = null
        lastSpeedMps = 0f
        jumpRun.clear()
    }

    fun offer(fix: GpsFix): Accepted? {
        val acc = fix.accuracyM
        if (acc != null && acc > maxAccuracyM) return null
        if (fix.speedMps != null && fix.speedMps * 3.6f > maxJumpKmh) return null
        val prev = lastGood
        if (prev == null) return accept(fix, null, addedM = 0.0)
        val dtMs = fix.timeMs - prev.timeMs
        if (dtMs <= 0) return null
        val straightM = Geo.distanceM(prev, fix)
        val impliedKmh = straightM / (dtMs / 1000.0) * 3.6
        if (impliedKmh > maxJumpKmh) {
            val run = jumpRun
            val consistent = run.isEmpty() || run.last().let { last ->
                val d = fix.timeMs - last.timeMs
                d > 0 && Geo.distanceM(last, fix) / (d / 1000.0) * 3.6 <= maxJumpKmh
            }
            if (!consistent) run.clear()
            run += fix
            if (run.size >= resyncAfter) {
                jumpRun = ArrayList()
                return accept(fix, null, addedM = 0.0)
            }
            return null
        }
        jumpRun.clear()
        val addedM = if (dtMs <= maxGapForSpeedIntegralMs && fix.speedMps != null) {
            (lastSpeedMps + fix.speedMps) / 2.0 * (dtMs / 1000.0)
        } else {
            straightM
        }
        return accept(fix, prev, addedM)
    }

    private fun accept(fix: GpsFix, prev: GpsFix?, addedM: Double): Accepted {
        val speedMps = fix.speedMps ?: if (prev != null) {
            (Geo.distanceM(prev, fix) / ((fix.timeMs - prev.timeMs) / 1000.0)).toFloat()
        } else {
            0f
        }
        lastGood = fix
        lastSpeedMps = speedMps
        return Accepted(fix, speedMps * 3.6f, addedM, fix.bearingDeg)
    }
}
