package dev.caraalink.hub.ui.speedo

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameMillis
import dev.caraalink.hub.ui.LocalHubTicks
import dev.caraalink.hub.ui.theme.rememberReducedMotion
import kotlin.math.exp

/**
 * Where the needle should point between GPS fixes (PLAN §8 row 24): the last Doppler speed plus the trend of the
 * last two fixes, looked ahead at most [maxLookAheadMs], never below 0.
 */
class SpeedGlide(val maxLookAheadMs: Long = 500) {
    private var lastV = 0f
    private var lastT = Long.MIN_VALUE
    private var slopePerMs = 0f

    fun onSample(kmh: Float, tMs: Long) {
        if (lastT != Long.MIN_VALUE) {
            val dt = tMs - lastT
            // Only trust a trend from two close fixes; across a gap or a duplicate, hold the speed.
            slopePerMs = if (dt in 100..3_000) (kmh - lastV) / dt else 0f
        }
        lastV = kmh
        lastT = tMs
    }

    fun target(nowMs: Long): Float {
        if (lastT == Long.MIN_VALUE) return lastV
        val ahead = (nowMs - lastT).coerceIn(0, maxLookAheadMs)
        return (lastV + slopePerMs * ahead).coerceAtLeast(0f)
    }

    companion object {
        /** First-order, critically damped approach: ~95 % of the way in 3 τ = 240 ms. */
        const val TAU_MS = 80f

        fun step(current: Float, target: Float, dtMs: Float): Float =
            current + (target - current) * (1f - exp(-dtMs / TAU_MS))
    }
}

/**
 * [speedKmh] as the gauge should draw it: glides between fixes (~250 ms) with a ≤ 0.5 s look-ahead. Raw value
 * when animations are off (tests, screenshots, reduced motion).
 */
@Composable
fun rememberGlidingSpeed(speedKmh: Float): Float {
    if (!LocalHubTicks.current || rememberReducedMotion()) return speedKmh
    val glide = remember { SpeedGlide() }
    var shown by remember { mutableFloatStateOf(speedKmh) }
    // Animates only after a new fix and stops once settled, so the UI goes idle between fixes (and in tests).
    LaunchedEffect(speedKmh) {
        // Frame time is the clock: fixes arrive on the main thread, so the frame after one is its time.
        val sampledAt = withFrameMillis { it }
        glide.onSample(speedKmh, sampledAt)
        var last = sampledAt
        while (true) {
            var target = 0f
            val settled = withFrameMillis { frame ->
                val dt = (frame - last).coerceIn(0, 100).toFloat()
                last = frame
                target = glide.target(frame)
                shown = SpeedGlide.step(shown, target, dt)
                frame - sampledAt > glide.maxLookAheadMs && kotlin.math.abs(shown - target) < 0.05f
            }
            if (settled) { shown = target; break }
        }
    }
    return shown
}
