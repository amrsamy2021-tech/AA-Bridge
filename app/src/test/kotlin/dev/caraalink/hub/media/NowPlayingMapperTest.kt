package dev.caraalink.hub.media

import dev.caraalink.hub.media.NowPlayingMapper.STATE_BUFFERING
import dev.caraalink.hub.media.NowPlayingMapper.STATE_NONE
import dev.caraalink.hub.media.NowPlayingMapper.STATE_PAUSED
import dev.caraalink.hub.media.NowPlayingMapper.STATE_PLAYING
import dev.caraalink.hub.media.NowPlayingMapper.STATE_STOPPED
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

/** U-MD-1: an active MediaSession's metadata to NowPlaying; null when nothing plays. */
class NowPlayingMapperTest {

    private val spotify = MediaSnapshot(
        packageName = "com.spotify.music", title = "Ya Msafer Wahdak", artist = "Mohamed Abdel Wahab", art = null,
        state = STATE_PLAYING, positionMs = 63_000, durationMs = 215_000, positionAtMs = 10_000,
    )
    private val podcast = spotify.copy(packageName = "com.google.android.apps.podcasts", title = "Episode 12",
        artist = null, state = STATE_PAUSED)

    @Test
    fun playingSessionFillsNowPlaying() {
        val np = NowPlayingMapper.toNowPlaying(spotify, nowMs = 10_000)!!
        assertEquals("Ya Msafer Wahdak", np.title)
        assertEquals("Mohamed Abdel Wahab", np.artist)
        assertTrue(np.playing)
        assertEquals(63_000L, np.positionMs)
        assertEquals(215_000L, np.durationMs)
        assertEquals("com.spotify.music", np.sourcePackage)
    }

    @Test
    fun nothingPlayingGivesNull() {
        assertNull(NowPlayingMapper.toNowPlaying(null))
        assertNull(NowPlayingMapper.pick(emptyList()))
        assertNull(NowPlayingMapper.toNowPlaying(spotify.copy(state = STATE_STOPPED)))
        assertNull(NowPlayingMapper.toNowPlaying(spotify.copy(state = STATE_NONE)))
        assertNull(NowPlayingMapper.toNowPlaying(spotify.copy(title = "  ")))
        assertNull(NowPlayingMapper.pick(listOf(spotify.copy(state = STATE_STOPPED), spotify.copy(title = null))))
    }

    @Test
    fun playingWinsOverAPausedSessionListedFirst() {
        assertSame(spotify, NowPlayingMapper.pick(listOf(podcast, spotify)))
        assertSame(podcast, NowPlayingMapper.pick(listOf(spotify.copy(state = STATE_STOPPED), podcast)))
    }

    @Test
    fun pausedSessionShowsAsPaused() {
        val np = NowPlayingMapper.toNowPlaying(podcast, nowMs = 99_000)!!
        assertFalse(np.playing)
        assertNull(np.artist)
        assertEquals(63_000L, np.positionMs) // a paused position does not move
    }

    @Test
    fun positionMovesOnWhilePlayingAndStopsAtTheEnd() {
        assertEquals(68_000L, NowPlayingMapper.toNowPlaying(spotify, nowMs = 15_000)!!.positionMs)
        assertEquals(215_000L, NowPlayingMapper.toNowPlaying(spotify, nowMs = 10_000_000)!!.positionMs)
        assertTrue(NowPlayingMapper.toNowPlaying(spotify.copy(state = STATE_BUFFERING))!!.playing)
    }

    @Test
    fun unknownDurationAndPositionStayNull() {
        val np = NowPlayingMapper.toNowPlaying(spotify.copy(positionMs = null, durationMs = 0))!!
        assertNull(np.positionMs)
        assertNull(np.durationMs)
    }
}
