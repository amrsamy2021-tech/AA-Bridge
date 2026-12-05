package dev.caraalink.hub.media

import android.graphics.Bitmap
import dev.caraalink.hub.core.NowPlaying

/**
 * One active media session as the listener sees it, with plain values instead of MediaController and
 * MediaMetadata so the choice and the mapping are tested on the JVM (U-MD-1).
 * [state] uses android.media.session.PlaybackState's STATE_* numbers.
 */
data class MediaSnapshot(
    val packageName: String,
    val title: String?,
    val artist: String?,
    val art: Bitmap?,
    val state: Int,
    val positionMs: Long?,
    val durationMs: Long?,
    /** elapsedRealtime of [positionMs], to move the position forward while playing. */
    val positionAtMs: Long? = null,
    val speed: Float = 1f,
)

object NowPlayingMapper {
    // PlaybackState.STATE_* (kept as numbers so this file needs no Android classes).
    const val STATE_NONE = 0
    const val STATE_STOPPED = 1
    const val STATE_PAUSED = 2
    const val STATE_PLAYING = 3
    const val STATE_FAST_FORWARDING = 4
    const val STATE_REWINDING = 5
    const val STATE_BUFFERING = 6
    const val STATE_ERROR = 7
    const val STATE_CONNECTING = 8
    const val STATE_SKIPPING_TO_PREVIOUS = 9
    const val STATE_SKIPPING_TO_NEXT = 10

    private val PLAYING = setOf(STATE_PLAYING, STATE_FAST_FORWARDING, STATE_REWINDING, STATE_BUFFERING,
        STATE_CONNECTING, STATE_SKIPPING_TO_NEXT, STATE_SKIPPING_TO_PREVIOUS)
    private val SHOWN = PLAYING + STATE_PAUSED

    fun isPlaying(state: Int) = state in PLAYING

    /**
     * The session the car should show: the first one playing, else the first paused one with a title
     * (sessions arrive in the system's priority order, most recent first). Null when nothing qualifies.
     */
    fun pick(sessions: List<MediaSnapshot>): MediaSnapshot? =
        sessions.firstOrNull { isPlaying(it.state) && !it.title.isNullOrBlank() }
            ?: sessions.firstOrNull { it.state in SHOWN && !it.title.isNullOrBlank() }

    /** [s] as the Hub's [NowPlaying], with the position moved on to [nowMs] while playing. */
    fun toNowPlaying(s: MediaSnapshot?, nowMs: Long? = null): NowPlaying? {
        if (s == null || s.title.isNullOrBlank() || s.state !in SHOWN) return null
        val playing = isPlaying(s.state)
        val duration = s.durationMs?.takeIf { it > 0 }
        var position = s.positionMs?.takeIf { it >= 0 }
        if (position != null && playing && s.state == STATE_PLAYING && nowMs != null && s.positionAtMs != null) {
            position += ((nowMs - s.positionAtMs).coerceAtLeast(0) * s.speed).toLong()
        }
        if (position != null && duration != null) position = position.coerceAtMost(duration)
        return NowPlaying(
            title = s.title.trim(), artist = s.artist?.trim()?.takeIf { it.isNotEmpty() }, art = s.art,
            playing = playing, positionMs = position, durationMs = duration, sourcePackage = s.packageName,
        )
    }
}
