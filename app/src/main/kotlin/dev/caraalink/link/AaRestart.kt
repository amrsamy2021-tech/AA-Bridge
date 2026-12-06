package dev.caraalink.link

/**
 * Restarts Android Auto to apply new margins or video settings (a bar <-> split switch, PLAN §8 row 26), in order:
 * stop the old session, wait until its teardown has finished (and gearhead has had its moment), then open the new
 * one. If the new session shows no video in time, it restarts once more. Pure logic over [Session] and [Scheduler]
 * so it is unit tested; CarSession runs it on the main thread.
 */
internal class AaRestart(
    private val session: Session,
    private val scheduler: Scheduler,
    private val now: () -> Long,
    private val log: (String) -> Unit,
) {
    /** What a restart needs from the car session. */
    interface Session {
        /** Stops the running session, if any, and returns a check for "its teardown has finished". */
        fun stopCurrent(): (() -> Boolean)?
        fun mayOpen(): Boolean
        fun open()
        fun showsAa(): Boolean
        fun hasVideo(): Boolean

        /** The restart is over without new video (or was not allowed): stop showing "switching". */
        fun gaveUp()
    }

    fun interface Scheduler {
        fun post(delayMs: Long, block: () -> Unit)
    }

    /** Bumped by each restart and by [cancel]; a pending step of an older restart sees the change and stops. */
    private var generation = 0

    fun restart(retriesLeft: Int = 1) {
        val gen = ++generation
        val tornDown = session.stopCurrent() ?: { true }
        val stoppedAt = now()
        fun waitForOld() {
            if (gen != generation) return
            val waited = now() - stoppedAt
            val oldGone = tornDown()
            if (!readyToOpen(oldGone, waited)) {
                scheduler.post(POLL_MS, ::waitForOld)
                return
            }
            log("AA restart: old session ${if (oldGone) "released" else "still closing"} after ${waited}ms -- opening")
            if (!session.mayOpen()) {
                session.gaveUp()
                return
            }
            session.open()
            scheduler.post(OPEN_DELAY_MS + STREAM_MS) { check(gen, retriesLeft) }
        }
        scheduler.post(POLL_MS, ::waitForOld)
    }

    /** Drops any pending step (the car session is going away or the driver left Android Auto). */
    fun cancel() {
        generation++
    }

    private fun check(gen: Int, retriesLeft: Int) {
        if (gen != generation || !session.showsAa() || session.hasVideo()) return
        if (retriesLeft > 0 && session.mayOpen()) {
            log("AA restart: no video ${STREAM_MS}ms after reopening -- retrying once")
            restart(retriesLeft - 1)
        } else {
            log("AA restart: still no video after the retry -- leaving it to the watchdog")
            session.gaveUp()
        }
    }

    companion object {
        /** At least this long after stopping the old session (gearhead's own teardown). */
        const val MIN_GAP_MS = 1_500L

        /** At most this long for the old session's teardown to finish. */
        const val MAX_WAIT_MS = 4_000L

        /** A restarted session with no video this long after it starts is restarted once more. */
        const val STREAM_MS = 8_000L

        /** openAndroidAuto waits this long for gearhead before the new session starts. */
        const val OPEN_DELAY_MS = 2_000L

        const val POLL_MS = 200L

        fun readyToOpen(oldGone: Boolean, waitedMs: Long): Boolean =
            (oldGone && waitedMs >= MIN_GAP_MS) || waitedMs >= MAX_WAIT_MS
    }
}
