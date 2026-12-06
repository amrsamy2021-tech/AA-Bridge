package dev.caraalink.hub.ui.aa

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * A bar <-> split switch restarts Android Auto (its margins are fixed for a session), which takes a few seconds.
 * This keeps the car's switch button from stacking restarts and tells the car screen to show "switching"
 * until the new session's first frame (PLAN §8 row 26). Times are wall-clock ms, passed in so tests control them.
 */
object AaSwitch {
    /** [busySince] when no switch is running. */
    const val IDLE = 0L

    /** Taps closer together than this are ignored. */
    const val DEBOUNCE_MS = 4_000L

    /** The overlay never stays longer than this, even if no frame ever arrives. */
    const val OVERLAY_MAX_MS = 15_000L

    private val since = MutableStateFlow(IDLE)

    /** When the switch in progress started, or [IDLE]. */
    val busySince: StateFlow<Long> = since.asStateFlow()

    @Volatile private var lastStartAt = IDLE

    fun busy(now: Long): Boolean = since.value != IDLE && now - since.value < OVERLAY_MAX_MS

    /** A tap on the car's switch button: true if it may switch now, false while one is still going. */
    @Synchronized
    fun tryBegin(now: Long): Boolean {
        val tooSoon = lastStartAt != IDLE && now - lastStartAt < DEBOUNCE_MS
        if (busy(now) || tooSoon) return false
        start(now)
        return true
    }

    /** A switch that did not come from the car button (the phone's settings): show the overlay too. */
    @Synchronized
    fun markBusy(now: Long) {
        if (!busy(now)) start(now)
    }

    /** The new session shows video, or the restart gave up: hide the overlay. */
    fun done() {
        since.value = IDLE
    }

    internal fun reset() {
        lastStartAt = IDLE
        since.value = IDLE
    }

    private fun start(now: Long) {
        lastStartAt = now
        since.value = now
    }

}
