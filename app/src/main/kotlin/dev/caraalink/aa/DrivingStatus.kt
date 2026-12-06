package dev.caraalink.aa

/**
 * The DrivingStatus sensor (SensorBatch field 13) we report to Android Auto (PLAN §8 row 26).
 *
 * We advertise SENSOR_DRIVING_STATUS_DATA in service discovery; until a value arrives AA assumes the car is
 * moving and blocks the keyboard (Maps search offered voice only). Stopped (under [STOP_KMH] or no GPS fix)
 * is UNRESTRICTED; moving is NO_KEYBOARD_INPUT. A new status is only reported once it has held for
 * [HOLD_MS], so stop-and-go traffic doesn't flip the keyboard on and off.
 */
class DrivingStatus(private val holdMs: Long = HOLD_MS) {
    private var reported: Int? = null
    private var pending: Int? = null
    private var pendingSince = 0L

    /** The status to send now, or null when nothing changed. The first call always reports. */
    fun update(speedKmh: Float, hasFix: Boolean, nowMs: Long): Int? {
        val target = target(speedKmh, hasFix)
        val current = reported
        if (current == null) {
            reported = target
            pending = null
            return target
        }
        if (target == current) {
            pending = null
            return null
        }
        if (pending != target) {
            pending = target
            pendingSince = nowMs
            return null
        }
        if (nowMs - pendingSince < holdMs) return null
        reported = target
        pending = null
        return target
    }

    companion object {
        const val UNRESTRICTED = 0
        const val NO_KEYBOARD_INPUT = 2
        const val STOP_KMH = 5f
        const val HOLD_MS = 3_000L

        fun target(speedKmh: Float, hasFix: Boolean): Int =
            if (!hasFix || speedKmh < STOP_KMH) UNRESTRICTED else NO_KEYBOARD_INPUT
    }
}
