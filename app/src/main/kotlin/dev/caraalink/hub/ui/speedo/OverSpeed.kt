package dev.caraalink.hub.ui.speedo

/**
 * Over-speed warning state (PLAN §8 row 22). Above the limit: [Phase.ALERT] (glow, banner, repeating tone) until
 * the driver taps "تمام"; then [Phase.ACKED] (thin red edge only) while still over. Re-arms only once the speed
 * drops [rearmBelowKmh] under the limit, like the drive engine's SpeedAlert.
 */
class OverSpeed(private val rearmBelowKmh: Float = 5f) {
    enum class Phase { NONE, ALERT, ACKED }

    var phase = Phase.NONE
        private set
    private var acked = false

    fun update(speedKmh: Float, limitKmh: Int, hasFix: Boolean = true): Phase {
        if (!hasFix) { phase = Phase.NONE; return phase }
        if (speedKmh <= limitKmh - rearmBelowKmh) acked = false
        phase = when {
            speedKmh <= limitKmh -> Phase.NONE
            acked -> Phase.ACKED
            else -> Phase.ALERT
        }
        return phase
    }

    /** The driver tapped "تمام": silence and hide the banner for this excursion. */
    fun acknowledge() {
        if (phase == Phase.ALERT) { acked = true; phase = Phase.ACKED }
    }
}

/**
 * Plays the warning tone; swapped for a fake in tests. The player repeats the tone every [OVERSPEED_BEEP_MS] on its
 * own thread between [start] and [stop], so a busy screen can never stretch or bunch the beeps (car test 4).
 */
interface OverSpeedSound {
    /** Takes transient audio focus (music ducks) and starts the repeating tone. Calling it again does nothing. */
    fun start()
    /** Stops the tone and gives the focus back. Safe to call when not started. */
    fun stop()
}

/** Seconds between warning tones. */
const val OVERSPEED_BEEP_MS = 2_000L

/** Which audio route a beep goes out on. */
enum class AlertChannel { NAVIGATION, MEDIA }

/**
 * Order to try the channels in: navigation guidance (ducks the music) while we hold focus; otherwise media first,
 * because Android Auto may hold focus and a refused navigation stream stays silent.
 */
fun alertChannels(focusGranted: Boolean): List<AlertChannel> =
    if (focusGranted) listOf(AlertChannel.NAVIGATION, AlertChannel.MEDIA) else listOf(AlertChannel.MEDIA, AlertChannel.NAVIGATION)
