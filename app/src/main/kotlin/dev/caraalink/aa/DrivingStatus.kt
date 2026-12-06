package dev.caraalink.aa

import android.content.SharedPreferences

/**
 * The DrivingStatus sensor (SensorBatch field 13) we report to Android Auto (PLAN §8 rows 26 and 29).
 *
 * We advertise SENSOR_DRIVING_STATUS_DATA in service discovery; until a value arrives AA assumes the car is
 * moving and blocks the keyboard. With [AaKeyboard.ALWAYS] (the default, Amr's call) we always report
 * UNRESTRICTED. With [AaKeyboard.PARKED], stopped (under [STOP_KMH] or no GPS fix) is UNRESTRICTED and moving
 * is NO_KEYBOARD_INPUT. A new status is only reported once it has held for [HOLD_MS], so stop-and-go traffic
 * doesn't flip the keyboard on and off.
 */
class DrivingStatus(private val holdMs: Long = HOLD_MS) {
    private var reported: Int? = null
    private var pending: Int? = null
    private var pendingSince = 0L

    /** The status to send now, or null when nothing changed. The first call (and the one after [reset]) reports. */
    fun update(speedKmh: Float, hasFix: Boolean, nowMs: Long, keyboard: AaKeyboard = AaKeyboard.PARKED): Int? {
        val target = target(speedKmh, hasFix, keyboard)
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

    /** Forget what was sent, so the next [update] reports again (AA asked for the sensor, or a new channel). */
    fun reset() {
        reported = null
        pending = null
    }

    companion object {
        const val UNRESTRICTED = 0
        const val NO_KEYBOARD_INPUT = 2
        const val STOP_KMH = 5f
        const val HOLD_MS = 3_000L

        fun target(speedKmh: Float, hasFix: Boolean, keyboard: AaKeyboard = AaKeyboard.PARKED): Int = when {
            keyboard == AaKeyboard.ALWAYS -> UNRESTRICTED
            !hasFix || speedKmh < STOP_KMH -> UNRESTRICTED
            else -> NO_KEYBOARD_INPUT
        }
    }
}

/** When Android Auto may show its keyboard (phone setting `hub_aa_keyboard`). */
enum class AaKeyboard(val key: String) {
    /** Any time, also while driving (default). Android Auto may still block it from the phone's own GPS. */
    ALWAYS("always"),

    /** Only when stopped (under 5 km/h) or without a GPS fix. */
    PARKED("parked"),
    ;

    companion object {
        const val PREF = "hub_aa_keyboard"

        fun of(key: String?): AaKeyboard = entries.firstOrNull { it.key == key } ?: ALWAYS

        fun read(prefs: SharedPreferences): AaKeyboard = of(prefs.getString(PREF, null))
    }
}
