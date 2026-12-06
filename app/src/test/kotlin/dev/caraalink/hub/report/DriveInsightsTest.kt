package dev.caraalink.hub.report

import dev.caraalink.hub.core.DriveEventKind
import dev.caraalink.hub.core.DriveState
import dev.caraalink.hub.core.PerfKind
import dev.caraalink.hub.insights.DriveInsights
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class DriveInsightsTest {
    @Test fun aDriveBecomesEventsAndRuns() {
        val d = DriveInsights()
        val out = ArrayList<DriveInsights.Out>()
        var t = 0L
        fun fix(kmh: Float, over: Boolean = false) {
            out += d.onFix(DriveState(hasFix = true, speedKmh = kmh, lat = 30.0, lon = 31.0, overLimit = over), kmh / 3.6f, t)
            t += 1_000
        }
        repeat(3) { fix(0f) }
        // 0 → 108 km/h at 9 km/h per second: 0-100 in about 11.1 s, plus a hard start on the way.
        for (k in 1..12) fix(9f * k)
        repeat(6) { fix(108f, over = true) }
        fix(95f) // −13 km/h/s: a hard brake, and the over-limit stretch ends
        out += d.end(t)
        val events = out.flatMap { it.events }.map { it.kind }
        val runs = out.flatMap { it.runs }
        assertTrue(DriveEventKind.HARD_BRAKE in events)
        assertEquals(1, events.count { it == DriveEventKind.OVER_LIMIT })
        assertEquals(11.1f, runs.single { it.kind == PerfKind.ZERO_100 }.result, 0.3f)
    }
}
