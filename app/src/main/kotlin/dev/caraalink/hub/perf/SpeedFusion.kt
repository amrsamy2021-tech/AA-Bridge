package dev.caraalink.hub.perf

import kotlin.math.abs
import kotlin.math.sqrt

/**
 * GPS speed (about 1 Hz) fused with the phone's linear-acceleration sensor into a ~10 Hz speed (FEATURES-v3 F7).
 *
 * The phone can sit in any mount at any angle, so the car's forward axis in phone coordinates is learned, not
 * assumed: between two fixes the mean acceleration vector is regressed on the GPS change of speed
 * (least squares, slowly forgetting so a re-mount is picked up). Once that fit explains the GPS well
 * ([mounted]), speed between fixes is the last GPS speed plus the integrated forward acceleration, pulled back
 * toward each new fix. Until then, or with the phone in a hand, it simply follows the GPS.
 */
class SpeedFusion(
    private val correction: Float = 0.7f,
    private val forget: Double = 0.97,
    private val minLearnAccel: Double = 0.6,
    private val emitEveryMs: Long = 100,
) {
    private val sxy = DoubleArray(3)
    private var syy = 0.0
    private var residual = 0.0
    private var explained = 0.0

    private var gpsMps: Double? = null
    private var gpsAtMs = 0L
    private var speedMps = 0.0
    private var lastAccelMs: Long? = null
    private var lastEmitMs = 0L

    // Mean acceleration vector since the last fix.
    private val acc = DoubleArray(3)
    private var accN = 0

    /** True when the learned forward axis explains the GPS speed changes well enough to trust between fixes. */
    var mounted = false
        private set

    /** The current fused speed in km/h. */
    val kmh: Float get() = (speedMps * 3.6).toFloat()

    /** A GPS fix's Doppler speed. Returns the fused speed in km/h after the correction. */
    fun onGps(mps: Float, atMs: Long): Float {
        val prev = gpsMps
        val dt = (atMs - gpsAtMs) / 1000.0
        if (prev != null && dt in 0.3..2.5 && accN >= 3) learn((mps - prev) / dt)
        gpsMps = mps.toDouble()
        gpsAtMs = atMs
        speedMps = if (mounted && prev != null) speedMps + correction * (mps - speedMps) else mps.toDouble()
        acc.fill(0.0)
        accN = 0
        return kmh
    }

    /**
     * One linear-acceleration sample (m/s², phone axes, gravity removed). Returns a fused speed in km/h at most
     * every [emitEveryMs] while [mounted], else null.
     */
    fun onAccel(ax: Float, ay: Float, az: Float, atMs: Long): Float? {
        acc[0] += ax.toDouble(); acc[1] += ay.toDouble(); acc[2] += az.toDouble(); accN++
        val last = lastAccelMs
        lastAccelMs = atMs
        if (!mounted || gpsMps == null || last == null) return null
        val dt = (atMs - last) / 1000.0
        if (dt <= 0.0 || dt > 0.2) return null
        // Forward acceleration: the sample projected on the learned unit axis.
        val fwd = (ax * sxy[0] + ay * sxy[1] + az * sxy[2]) / axisLen().coerceAtLeast(1e-9)
        speedMps = (speedMps + fwd * dt).coerceAtLeast(0.0)
        if (atMs - lastEmitMs < emitEveryMs) return null
        lastEmitMs = atMs
        return kmh
    }

    private fun axisLen(): Double = sqrt(sxy[0] * sxy[0] + sxy[1] * sxy[1] + sxy[2] * sxy[2])

    private fun learn(gpsAccel: Double) {
        val m = DoubleArray(3) { acc[it] / accN }
        // How well the current axis predicted this interval, before learning from it.
        if (syy > 0.0) {
            val len = axisLen()
            val pred = if (len > 0) (m[0] * sxy[0] + m[1] * sxy[1] + m[2] * sxy[2]) / len else 0.0
            residual = residual * forget + abs(pred - gpsAccel)
            explained = explained * forget + abs(gpsAccel)
        }
        if (abs(gpsAccel) < minLearnAccel) return
        for (k in 0..2) sxy[k] = sxy[k] * forget + m[k] * gpsAccel
        syy = syy * forget + gpsAccel * gpsAccel
        mounted = syy >= MIN_EVIDENCE && explained > 0.0 && residual / explained < MAX_ERROR
    }

    companion object {
        /** About ten seconds of firm (≥ 1.5 m/s²) acceleration or braking. */
        private const val MIN_EVIDENCE = 20.0
        private const val MAX_ERROR = 0.35
    }
}
