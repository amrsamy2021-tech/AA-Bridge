package dev.caraalink.hub.ui.welcome

import kotlin.math.floor

/** Two neighbouring frames and how much of [to] to draw over [from]. */
data class FrameMix(val from: Int, val to: Int, val mix: Float)

/**
 * Pure timing for the Welcome car turntable (PLAN §8 rows 5, 27). Position is a loop phase in [0, 1): the clip
 * is a seamless loop (the shipped full 360: its last frame flows into its first), so phase 1 is phase 0 again. Between two decoded
 * frames the turntable cross-blends, so it moves smoothly at the display's rate however few frames it holds.
 */
object TurntableMotion {
    /** Phase folded into [0, 1). */
    fun wrap(phase: Float): Float = (phase - floor(phase)).let { if (it >= 1f) 0f else it }

    /** Phase after [elapsedMs] of auto play through a loop that lasts [loopMs]. */
    fun advance(phase: Float, elapsedMs: Float, loopMs: Long): Float =
        if (loopMs <= 0) phase else wrap(phase + elapsedMs / loopMs)

    /** Phase after a horizontal drag of [dx] px, [pxPerFrame] per frame of a [count]-frame loop. */
    fun drag(phase: Float, dx: Float, pxPerFrame: Float, count: Int): Float =
        if (count <= 0 || pxPerFrame <= 0f) phase else wrap(phase + dx / pxPerFrame / count)

    /** Which frames to draw at [phase]; the last frame blends into the first, closing the loop. */
    fun mixAt(phase: Float, count: Int): FrameMix {
        if (count <= 1) return FrameMix(0, 0, 0f)
        val pos = wrap(phase) * count
        val from = pos.toInt().coerceIn(0, count - 1)
        return FrameMix(from, (from + 1) % count, pos - from)
    }

    /** [want] evenly spaced frame indices out of [total] (all when there are fewer), ascending and distinct. */
    fun keptFrames(total: Int, want: Int): IntArray = when {
        total <= 0 || want <= 0 -> IntArray(0)
        total <= want -> IntArray(total) { it }
        else -> IntArray(want) { (it.toLong() * total / want).toInt() }
    }
}
