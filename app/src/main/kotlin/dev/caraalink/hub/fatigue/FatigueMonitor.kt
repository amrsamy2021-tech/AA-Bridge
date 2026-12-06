package dev.caraalink.hub.fatigue

import dev.caraalink.hub.core.FatigueReason
import java.time.Instant
import java.time.ZoneId

/**
 * "Time for a break" by fixed rules (FEATURES-v3 F10, U-FT-1). It does not claim to detect drowsiness:
 * - more than [longDriveMs] of driving (default 2 h), where stops shorter than [restMs] (10 min) do not count as rest;
 * - or more than [nightDriveMs] (45 min) of driving between midnight and [nightEndHour] (5 AM).
 *
 * Driving time counts only while moving; a short stop pauses the count, a real rest resets it.
 * «فكّرني بعد 30 د» snoozes for [snoozeMs]; «هقف دلوقتي» quiets it until the rest, or [dismissMaxMs] at most.
 */
class FatigueMonitor(
    private val zone: () -> ZoneId = ZoneId::systemDefault,
    private val longDriveMs: Long = 2 * HOUR,
    private val nightDriveMs: Long = 45 * MINUTE,
    private val restMs: Long = 10 * MINUTE,
    private val snoozeMs: Long = 30 * MINUTE,
    private val dismissMaxMs: Long = HOUR,
    private val nightEndHour: Int = 5,
) {
    data class Alert(val reason: FatigueReason, val drivingMinutes: Int)

    private var drivingMs = 0L
    private var nightMs = 0L
    private var lastMs: Long? = null
    private var stoppedSinceMs: Long? = null
    private var quietUntilMs = 0L

    var alert: Alert? = null
        private set

    /** About once a second. Returns the current alert (null = none). */
    fun tick(nowMs: Long, moving: Boolean): Alert? {
        val dt = lastMs?.let { (nowMs - it).coerceIn(0, MAX_STEP_MS) } ?: 0L
        lastMs = nowMs
        if (moving) {
            stoppedSinceMs = null
            drivingMs += dt
            if (isNight(nowMs)) nightMs += dt
        } else {
            val since = stoppedSinceMs ?: nowMs.also { stoppedSinceMs = it }
            if (nowMs - since >= restMs) rested()
        }
        alert = when {
            nowMs < quietUntilMs -> null
            drivingMs >= longDriveMs -> Alert(FatigueReason.LONG_DRIVE, minutes())
            nightMs >= nightDriveMs -> Alert(FatigueReason.NIGHT_DRIVE, minutes())
            else -> null
        }
        return alert
    }

    fun snooze(nowMs: Long) {
        quietUntilMs = nowMs + snoozeMs
        alert = null
    }

    fun dismiss(nowMs: Long) {
        quietUntilMs = nowMs + dismissMaxMs
        alert = null
    }

    /** A drive session ended (link down): whatever comes next starts fresh only after a real rest, as usual. */
    fun reset() {
        rested()
        lastMs = null
        stoppedSinceMs = null
    }

    val drivingMinutes: Int get() = minutes()

    private fun rested() {
        drivingMs = 0
        nightMs = 0
        quietUntilMs = 0
        alert = null
    }

    private fun minutes() = (drivingMs / MINUTE).toInt()

    private fun isNight(nowMs: Long): Boolean = Instant.ofEpochMilli(nowMs).atZone(zone()).hour < nightEndHour

    private companion object {
        const val MINUTE = 60_000L
        const val HOUR = 60 * MINUTE
        /** A gap in ticks (phone asleep) longer than this is not counted as driving. */
        const val MAX_STEP_MS = 5_000L
    }
}
