package dev.caraalink.hub.alerts

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

/**
 * What the driver silenced from the car (car test 4, Amr's ask): «سكوت ٣٠ ث» on the over-speed warning, and
 * «طوارئ», which hides and silences every alert (over-speed, cameras, bumps, rest) until he taps the red
 * strip again or the car link ends. Process-wide and in memory only: a new drive always starts with alerts on.
 */
class AlertMute(private val now: () -> Long = System::currentTimeMillis) {

    data class State(
        val emergency: Boolean = false,
        /** Wall-clock time the over-speed snooze ends; 0 = not snoozed. */
        val overSpeedSnoozeUntilMs: Long = 0,
    ) {
        fun overSpeedSnoozed(nowMs: Long) = nowMs < overSpeedSnoozeUntilMs

        /** Whole seconds of snooze left at [nowMs], 0 when none. */
        fun snoozeLeftSec(nowMs: Long): Int = ((overSpeedSnoozeUntilMs - nowMs).coerceAtLeast(0) + 999).div(1000).toInt()
    }

    private val _state = MutableStateFlow(State())
    val state: StateFlow<State> = _state.asStateFlow()

    /** The clock this state is kept on (the system clock in the app, a fake one in tests). */
    fun nowMs(): Long = now()

    /** True while emergency mode hides every alert. */
    val emergency: Boolean get() = _state.value.emergency

    /** True when over-speed must stay quiet now: emergency, or a running snooze. */
    fun overSpeedQuiet(): Boolean = _state.value.let { it.emergency || it.overSpeedSnoozed(now()) }

    fun snoozeOverSpeed(forMs: Long = SNOOZE_MS) = _state.update { it.copy(overSpeedSnoozeUntilMs = now() + forMs) }

    fun setEmergency(on: Boolean) = _state.update { it.copy(emergency = on) }

    /** The car link ended: everything back on for the next drive. */
    fun reset() { _state.value = State() }

    companion object {
        const val SNOOZE_MS = 30_000L

        /** The one the app uses; tests make their own. */
        val shared = AlertMute()
    }
}
