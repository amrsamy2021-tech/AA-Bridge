package dev.caraalink.hub.road

/**
 * Steadies the road limit the over-speed warning keeps to (car test 4). GPS jitter at junctions and side streets
 * made the matched road, and so the limit, flip every few seconds: the warning rang, stopped and rang again, and
 * the music ducked in and out. A higher limit (or the same) applies at once, since it can only silence a warning;
 * a lower one, or losing the road, must hold for [holdMs] first.
 */
class LimitSmoother(private val holdMs: Long = HOLD_MS) {
    private var shown: Int? = null
    private var hasPending = false
    private var pending: Int? = null
    private var pendingSinceMs = 0L

    fun update(kmh: Int?, nowMs: Long): Int? {
        val current = shown
        when {
            kmh == current -> hasPending = false
            current != null && kmh != null && kmh > current -> { shown = kmh; hasPending = false }
            !hasPending || pending != kmh -> { hasPending = true; pending = kmh; pendingSinceMs = nowMs }
            nowMs - pendingSinceMs >= holdMs -> { shown = kmh; hasPending = false }
        }
        return shown
    }

    fun reset() {
        shown = null
        hasPending = false
    }

    companion object { const val HOLD_MS = 5_000L }
}
