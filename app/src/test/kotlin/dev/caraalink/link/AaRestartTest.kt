package dev.caraalink.link

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AaRestartTest {

    /** A main-thread stand-in: runs posted steps in time order as the clock moves. */
    private class FakeLoop {
        var now = 0L
        private val pending = mutableListOf<Pair<Long, () -> Unit>>()
        val scheduler = AaRestart.Scheduler { delayMs, block -> pending += (now + delayMs) to block }

        fun advance(ms: Long) {
            val until = now + ms
            while (true) {
                val next = pending.filter { it.first <= until }.minByOrNull { it.first } ?: break
                pending.remove(next)
                now = next.first
                next.second()
            }
            now = until
        }
    }

    private class FakeSession : AaRestart.Session {
        var stops = 0
        var opens = 0
        var gaveUp = 0
        var tornDown = false
        var video = false
        var allowed = true
        val openedAt = mutableListOf<Long>()
        lateinit var loop: FakeLoop

        override fun stopCurrent(): (() -> Boolean) {
            stops++
            tornDown = false
            video = false
            return { tornDown }
        }
        override fun mayOpen() = allowed
        override fun open() {
            opens++
            openedAt += loop.now
        }
        override fun showsAa() = true
        override fun hasVideo() = video
        override fun gaveUp() {
            gaveUp++
        }
    }

    private val loop = FakeLoop()
    private val session = FakeSession().also { it.loop = loop }
    private val restart = AaRestart(session, loop.scheduler, { loop.now }, {})

    @Test
    fun opensOnlyAfterTheOldSessionIsReleasedAndTheGap() {
        restart.restart()
        loop.advance(1_000)
        session.tornDown = true
        loop.advance(400)
        assertEquals("not before the minimum gap", 0, session.opens)
        loop.advance(400)
        assertEquals(1, session.opens)
        assertTrue(session.openedAt.single() in AaRestart.MIN_GAP_MS..AaRestart.MIN_GAP_MS + AaRestart.POLL_MS)
    }

    @Test
    fun opensAnywayWhenTheOldSessionNeverFinishesClosing() {
        restart.restart()
        loop.advance(AaRestart.MAX_WAIT_MS + AaRestart.POLL_MS)
        assertEquals(1, session.opens)
    }

    @Test
    fun retriesOnceWhenNoVideoComesThenGivesUp() {
        session.tornDown = true
        restart.restart()
        loop.advance(AaRestart.MAX_WAIT_MS + AaRestart.OPEN_DELAY_MS + AaRestart.STREAM_MS + 1_000)
        assertEquals("second restart", 2, session.stops)
        session.tornDown = true
        loop.advance(AaRestart.MAX_WAIT_MS + AaRestart.OPEN_DELAY_MS + AaRestart.STREAM_MS + 1_000)
        assertEquals(2, session.opens)
        assertEquals("no third restart", 2, session.stops)
        assertEquals(1, session.gaveUp)
    }

    @Test
    fun noRetryWhenVideoArrives() {
        restart.restart()
        session.tornDown = true
        loop.advance(AaRestart.MAX_WAIT_MS)
        session.video = true
        loop.advance(AaRestart.OPEN_DELAY_MS + AaRestart.STREAM_MS + 1_000)
        assertEquals(1, session.stops)
        assertEquals(0, session.gaveUp)
    }

    @Test
    fun aNewerRestartOrCancelDropsPendingSteps() {
        restart.restart()
        restart.restart()
        session.tornDown = true
        loop.advance(AaRestart.MAX_WAIT_MS)
        assertEquals("only the newest restart opens", 1, session.opens)
        restart.restart()
        restart.cancel()
        loop.advance(AaRestart.MAX_WAIT_MS * 2)
        assertEquals(1, session.opens)
    }

    @Test
    fun notAllowedToOpenHidesTheOverlay() {
        session.allowed = false
        restart.restart()
        loop.advance(AaRestart.MAX_WAIT_MS + AaRestart.POLL_MS)
        assertEquals(0, session.opens)
        assertEquals(1, session.gaveUp)
    }

    @Test
    fun readyRule() {
        assertFalse(AaRestart.readyToOpen(oldGone = true, waitedMs = AaRestart.MIN_GAP_MS - 1))
        assertTrue(AaRestart.readyToOpen(oldGone = true, waitedMs = AaRestart.MIN_GAP_MS))
        assertFalse(AaRestart.readyToOpen(oldGone = false, waitedMs = AaRestart.MAX_WAIT_MS - 1))
        assertTrue(AaRestart.readyToOpen(oldGone = false, waitedMs = AaRestart.MAX_WAIT_MS))
    }
}
