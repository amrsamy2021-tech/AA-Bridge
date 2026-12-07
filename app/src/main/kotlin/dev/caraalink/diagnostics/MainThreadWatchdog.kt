package dev.caraalink.diagnostics

import android.os.Build
import android.os.Handler
import android.os.HandlerThread
import android.os.Looper
import android.os.SystemClock
import android.util.Log

/**
 * Measures how late the main thread (car touches, drawing) answers, so a laggy drive shows up in the log with
 * numbers instead of guesses (car test 4: touches landed 10-15 s late). Every [PERIOD_MS] it posts a ping to the
 * main thread from its own thread; a ping that runs more than [STALL_MS] late is logged under "HubPerf", and once a
 * minute a summary line gives the worst delay and how many stalls there were. Costs one tiny post a second.
 */
object MainThreadWatchdog {
    private const val TAG = "HubPerf"
    private const val PERIOD_MS = 1_000L
    private const val STALL_MS = 250L
    private const val SUMMARY_EVERY = 60

    @Volatile private var started = false

    fun start() {
        // Not under Robolectric: a ping every second would keep the tests' main looper from ever going idle.
        if (started || Build.FINGERPRINT == "robolectric") return
        started = true
        val main = Handler(Looper.getMainLooper())
        val own = Handler(HandlerThread("hub-watchdog").apply { start() }.looper)
        var pings = 0
        var stalls = 0
        var worstMs = 0L
        val tick = object : Runnable {
            override fun run() {
                val sent = SystemClock.uptimeMillis()
                main.post {
                    val lateMs = SystemClock.uptimeMillis() - sent
                    own.post {
                        if (lateMs > STALL_MS) {
                            stalls++
                            Log.w(TAG, "main thread answered ${lateMs} ms late")
                        }
                        worstMs = maxOf(worstMs, lateMs)
                        if (++pings % SUMMARY_EVERY == 0) {
                            Log.i(TAG, "last minute: worst ${worstMs} ms, $stalls stall(s) over ${STALL_MS} ms")
                            stalls = 0
                            worstMs = 0
                        }
                    }
                }
                own.postDelayed(this, PERIOD_MS)
            }
        }
        own.post(tick)
        Log.i(TAG, "watchdog on")
    }
}
