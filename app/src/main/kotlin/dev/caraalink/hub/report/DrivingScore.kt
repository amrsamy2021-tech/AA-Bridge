package dev.caraalink.hub.report

import kotlin.math.min
import kotlin.math.roundToInt

/**
 * The month's driving score, 0–100 (FEATURES-v3 F6, U-SC-1): 100 minus capped penalties for hard brakes and hard
 * starts per 100 km, the share of driving time over the limit, and long stints after midnight. Each penalty has a
 * cap, so one bad habit cannot take the whole score.
 */
object DrivingScore {

    data class Input(
        val km: Float,
        val drivingSec: Float,
        val hardBrakes: Int,
        val hardAccels: Int,
        val overLimitSec: Float,
        /** Stints of more than 45 minutes between 00:00 and 05:00. */
        val lateStints: Int,
    )

    /** What each habit cost, for the report's "why" line. */
    data class Result(val score: Int, val brakes: Float, val accels: Float, val speeding: Float, val late: Float)

    enum class Grade { EXCELLENT, CALM, CAREFUL, ROUGH }

    const val MIN_KM = 30f
    private const val PER_BRAKE = 6f
    private const val PER_ACCEL = 3f
    private const val PER_OVER_PERCENT = 1.5f
    private const val PER_LATE = 3f

    /** Null under [MIN_KM]: too little driving to judge. */
    fun of(i: Input): Result? {
        if (i.km < MIN_KM) return null
        val per100 = 100f / i.km
        val brakes = min(30f, i.hardBrakes * per100 * PER_BRAKE)
        val accels = min(20f, i.hardAccels * per100 * PER_ACCEL)
        val overPct = if (i.drivingSec > 0f) i.overLimitSec / i.drivingSec * 100f else 0f
        val speeding = min(35f, overPct * PER_OVER_PERCENT)
        val late = min(15f, i.lateStints * PER_LATE)
        val score = (100f - brakes - accels - speeding - late).roundToInt().coerceIn(0, 100)
        return Result(score, brakes, accels, speeding, late)
    }

    fun grade(score: Int): Grade = when {
        score >= 90 -> Grade.EXCELLENT
        score >= 75 -> Grade.CALM
        score >= 60 -> Grade.CAREFUL
        else -> Grade.ROUGH
    }
}
