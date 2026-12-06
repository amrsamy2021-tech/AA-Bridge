package dev.caraalink.hub.audio.eq

import kotlin.math.abs
import kotlin.math.log10
import kotlin.math.max
import kotlin.math.min

/**
 * What the audio engine applies, per channel: ten band gains plus input gain, output limiter and surround.
 * Pure data, computed by [EqMath.plan]; the Android side only copies it into the effects.
 */
data class EqPlan(
    val enabled: Boolean,
    val leftDb: List<Float>,
    val rightDb: List<Float>,
    val inputGainDb: Float,
    /** Virtualizer strength, 0-1000. */
    val surroundStrength: Int,
) {
    companion object {
        val OFF = EqPlan(false, List(EqBands.COUNT) { 0f }, List(EqBands.COUNT) { 0f }, 0f, 0)
    }
}

/** The equalizer's sound rules, kept free of Android so every number is unit-tested. */
object EqMath {
    /** Bass knob at 100 = this many dB on the lowest band. */
    const val BASS_MAX_DB = 9f
    /** Low-shelf shape of the bass knob over the bands (full at 31 Hz, gone by 500 Hz). */
    val BASS_SHAPE = listOf(1f, 0.85f, 0.55f, 0.2f, 0f, 0f, 0f, 0f, 0f, 0f)

    /** Loudness knob at 100 = this many dB on the contour's peak. */
    const val LOUD_MAX_DB = 6f
    /** Loudness contour: lifts lows and highs that ears lose at low volume, leaves the voice range alone. */
    val LOUD_SHAPE = listOf(1f, 0.8f, 0.45f, 0.1f, 0f, 0f, 0f, 0.15f, 0.5f, 0.7f)

    /** Speed volume: the prototype's bars, +1 dB per 20 km/h from 60 up to +5 dB at 140. */
    const val SPEED_MAX_DB = 5f

    /** Balance at ±100 mutes the other side down to this. */
    const val BALANCE_FLOOR_DB = -60f

    fun speedBoostDb(kmh: Float): Float =
        if (kmh < 60f) 0f else min(SPEED_MAX_DB, ((kmh - 40f) / 20f).toInt().toFloat())

    /** Attenuation of the left and right side for a balance of -100..100 (positive = toward the right). */
    fun balanceDb(balance: Int): Pair<Float, Float> {
        val b = balance.coerceIn(-100, 100)
        val cut = { amount: Int -> if (amount <= 0) 0f else max(BALANCE_FLOOR_DB, 20f * log10(1f - amount / 100f)) }
        return cut(b) to cut(-b)
    }

    /**
     * The whole chain for [s] at the current smoothed [speedDb]. Input gain backs off by half of the largest
     * boost so a hot curve doesn't slam the limiter; the limiter still catches any peak that gets through.
     */
    fun plan(s: EqSettings, speedDb: Float = 0f): EqPlan {
        val n = s.normalized()
        if (!n.on) return EqPlan.OFF
        val bassDb = BASS_MAX_DB * n.bass / 100f
        val loudDb = LOUD_MAX_DB * n.loudness / 100f
        val curve = List(EqBands.COUNT) { i -> n.bands[i] + bassDb * BASS_SHAPE[i] + loudDb * LOUD_SHAPE[i] }
        val headroom = max(0f, curve.max()) / 2f
        val (leftCut, rightCut) = balanceDb(n.balance)
        val speed = if (n.speedVolume) speedDb.coerceIn(0f, SPEED_MAX_DB) else 0f
        return EqPlan(
            enabled = true,
            leftDb = curve.map { it + leftCut },
            rightDb = curve.map { it + rightCut },
            inputGainDb = speed - headroom,
            surroundStrength = n.surround * 10,
        )
    }
}

/**
 * Glides the speed boost toward its target at [dbPerSecond], so passing 60 km/h is a gentle swell
 * rather than a step. [next] takes the time since the last call.
 */
class SpeedBoostGlide(private val dbPerSecond: Float = 1f) {
    var current = 0f
        private set

    fun next(targetDb: Float, dtMs: Long): Float {
        val step = dbPerSecond * dtMs.coerceIn(0, 5_000) / 1_000f
        val diff = targetDb - current
        current = if (abs(diff) <= step) targetDb else current + step * if (diff > 0) 1 else -1
        return current
    }
}

/**
 * Which audio sessions get the equalizer. AA audio we decode ourselves wins; otherwise the whole output mix
 * (session 0) if the phone allows it; otherwise each music app that announced its session.
 */
object EqTargets {
    const val GLOBAL = 0

    fun choose(aaTrack: Int?, globalAllowed: Boolean, playerSessions: Set<Int>): Set<Int> = when {
        aaTrack != null -> setOf(aaTrack)
        globalAllowed -> setOf(GLOBAL)
        else -> playerSessions
    }
}
