package dev.caraalink.hub.motion

import dev.caraalink.hub.core.MotionEvent
import kotlin.math.abs
import kotlin.math.acos
import kotlin.math.max
import kotlin.math.sqrt

/**
 * The one sensor engine (FEATURES-v3 F9, U-MO-1): linear acceleration split along gravity, so it works however
 * the phone sits in its mount.
 *
 * - **Mounted**: the gravity direction has held within [mountedWobbleDeg] for [mountedForMs]; it drops when the
 *   phone tilts by more than [handheldWobbleDeg] (picked up). Bumps and harsh events count only while mounted,
 *   so shaking the phone in a hand never shows up as a pothole.
 * - **Bump**: a vertical jolt above [bumpG] while faster than [bumpMinKmh], with the vertical part dominating.
 * - **Hard brake / accel**: horizontal force above [harshG] held for [harshHoldMs]; GPS speed says which one.
 *
 * Plain Kotlin: feed [onSample] from the sensors and [onSpeed] from GPS; events come back as return values.
 */
class MotionEngine(
    private val bumpG: Float = 0.35f,
    private val bumpMinKmh: Float = 15f,
    private val bumpGapMs: Long = 1_500,
    private val harshG: Float = 0.33f,
    private val harshHoldMs: Long = 400,
    private val harshGapMs: Long = 3_000,
    private val mountedWobbleDeg: Float = 6f,
    private val handheldWobbleDeg: Float = 15f,
    private val mountedForMs: Long = 2_000,
) {
    var mounted = false
        private set

    private var speedKmh = 0f
    private val speeds = ArrayDeque<Pair<Long, Float>>() // (time, km/h) of the last few GPS fixes

    private var refGravity: FloatArray? = null
    private var steadySinceMs: Long? = null

    private var lastBumpMs = Long.MIN_VALUE / 2
    private var harshSinceMs: Long? = null
    private var harshPeak = 0f
    private var lastHarshMs = Long.MIN_VALUE / 2

    fun onSpeed(atMs: Long, kmh: Float) {
        speedKmh = kmh
        speeds.addLast(atMs to kmh)
        while (speeds.size > 1 && atMs - speeds.first().first > SPEED_WINDOW_MS) speeds.removeFirst()
    }

    /**
     * One sensor reading: [linear] = acceleration without gravity, [gravity] = the gravity vector, both m/s² in
     * phone axes. Returns the events this reading completed (usually none).
     */
    fun onSample(atMs: Long, linear: FloatArray, gravity: FloatArray): List<MotionEvent> {
        val gNorm = norm(gravity)
        if (gNorm < 1f) return emptyList() // no gravity estimate yet
        val up = FloatArray(3) { gravity[it] / gNorm }
        val out = ArrayList<MotionEvent>(1)

        updateMounted(atMs, up)?.let(out::add)
        if (!mounted) {
            harshSinceMs = null
            return out
        }

        val vertical = linear[0] * up[0] + linear[1] * up[1] + linear[2] * up[2]
        val hx = linear[0] - vertical * up[0]
        val hy = linear[1] - vertical * up[1]
        val hz = linear[2] - vertical * up[2]
        val verticalG = abs(vertical) / G
        val horizontalG = sqrt(hx * hx + hy * hy + hz * hz) / G

        if (speedKmh >= bumpMinKmh && verticalG >= bumpG && verticalG > horizontalG && atMs - lastBumpMs >= bumpGapMs) {
            lastBumpMs = atMs
            out += MotionEvent.Bump(atMs, verticalG, null, null, null)
        }

        if (horizontalG >= harshG) {
            if (harshSinceMs == null) { harshSinceMs = atMs; harshPeak = 0f }
            harshPeak = max(harshPeak, horizontalG)
            val since = harshSinceMs!!
            if (atMs - since >= harshHoldMs && atMs - lastHarshMs >= harshGapMs) {
                when (speedTrend()) {
                    Trend.SLOWING -> MotionEvent.HardBrake(atMs, harshPeak, null, null)
                    Trend.SPEEDING_UP -> MotionEvent.HardAccel(atMs, harshPeak, null, null)
                    Trend.STEADY -> null // cornering or a rough road: neither
                }?.let { lastHarshMs = atMs; out += it }
            }
        } else {
            harshSinceMs = null
        }
        return out
    }

    private enum class Trend { SLOWING, SPEEDING_UP, STEADY }

    /** GPS speed change between the last two fixes, in m/s². GPS lags the sensors by up to a second, so the
     *  harsh force is held for [harshHoldMs] and checked again on every sample while it lasts. */
    private fun speedTrend(): Trend {
        if (speeds.size < 2) return Trend.STEADY
        val (t0, v0) = speeds[speeds.size - 2]
        val (t1, v1) = speeds.last()
        val dt = (t1 - t0) / 1000f
        if (dt <= 0f) return Trend.STEADY
        val a = (v1 - v0) / 3.6f / dt
        return when {
            a <= -TREND_MPS2 -> Trend.SLOWING
            a >= TREND_MPS2 -> Trend.SPEEDING_UP
            else -> Trend.STEADY
        }
    }

    private fun updateMounted(atMs: Long, up: FloatArray): MotionEvent? {
        val ref = refGravity
        if (ref == null) {
            refGravity = up
            steadySinceMs = atMs
            return null
        }
        val wobble = angleDeg(ref, up)
        if (wobble > (if (mounted) handheldWobbleDeg else mountedWobbleDeg)) {
            // Moved: the new direction is the new reference; a mounted phone becomes handheld.
            refGravity = up
            steadySinceMs = atMs
            if (mounted) { mounted = false; return MotionEvent.Mounted(atMs, false) }
            return null
        }
        if (!mounted && atMs - (steadySinceMs ?: atMs) >= mountedForMs) {
            mounted = true
            return MotionEvent.Mounted(atMs, true)
        }
        return null
    }

    private fun angleDeg(a: FloatArray, b: FloatArray): Float {
        val dot = (a[0] * b[0] + a[1] * b[1] + a[2] * b[2]).coerceIn(-1f, 1f)
        return Math.toDegrees(acos(dot.toDouble())).toFloat()
    }

    private fun norm(v: FloatArray) = sqrt(v[0] * v[0] + v[1] * v[1] + v[2] * v[2])

    private companion object {
        const val G = 9.80665f
        const val SPEED_WINDOW_MS = 3_000L
        const val TREND_MPS2 = 1.5f
    }
}
