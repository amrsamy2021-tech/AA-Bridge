package dev.caraalink.hub.report

import dev.caraalink.hub.core.DriveEventKind

/**
 * Hard brakes and hard starts from the GPS speed (FEATURES-v3 F6). About 0.3 g each way: a change of
 * [brakeKmhPerS] or [accelKmhPerS] between two fixes no more than [maxGapMs] apart, above [minKmh].
 * One event per [cooldownMs], so one long stop is not counted three times.
 * The phone's motion sensors (wave 3) can later feed the same events; the report does not care where they came from.
 */
class HarshDetector(
    private val brakeKmhPerS: Float = 11f,
    private val accelKmhPerS: Float = 9f,
    private val minKmh: Float = 15f,
    private val maxGapMs: Long = 2_500,
    private val cooldownMs: Long = 4_000,
) {
    /** A detected event and its strength in km/h per second. */
    data class Hit(val kind: DriveEventKind, val kmhPerS: Float, val atMs: Long)

    private var prevKmh: Float? = null
    private var prevMs = 0L
    private var lastHitMs = Long.MIN_VALUE / 2

    fun reset() { prevKmh = null }

    fun update(speedKmh: Float, atMs: Long): Hit? {
        val prev = prevKmh
        val dtMs = atMs - prevMs
        prevKmh = speedKmh
        prevMs = atMs
        if (prev == null || dtMs <= 0 || dtMs > maxGapMs) return null
        if (atMs - lastHitMs < cooldownMs) return null
        val rate = (speedKmh - prev) / (dtMs / 1000f)
        val hit = when {
            rate <= -brakeKmhPerS && prev >= minKmh -> Hit(DriveEventKind.HARD_BRAKE, -rate, atMs)
            rate >= accelKmhPerS && speedKmh >= minKmh -> Hit(DriveEventKind.HARD_ACCEL, rate, atMs)
            else -> null
        }
        if (hit != null) lastHitMs = atMs
        return hit
    }
}

/**
 * Time over the speed limit (FEATURES-v3 F6): a stretch over the limit becomes one event of its length in seconds
 * when it ends. Stretches under [minSec] (a quick overtake, a GPS blip) are ignored.
 */
class OverLimitMeter(private val minSec: Float = 3f) {
    private var sinceMs: Long? = null

    /** Returns the length in seconds of a stretch that just ended, else null. */
    fun update(over: Boolean, atMs: Long): Float? {
        val since = sinceMs
        return when {
            over && since == null -> { sinceMs = atMs; null }
            !over && since != null -> { sinceMs = null; ((atMs - since) / 1000f).takeIf { it >= minSec } }
            else -> null
        }
    }

    /** Closes an open stretch (link down). */
    fun flush(atMs: Long): Float? = update(false, atMs)
}
