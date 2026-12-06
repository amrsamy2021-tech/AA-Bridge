package dev.caraalink.hub.insights

import dev.caraalink.hub.core.DriveEvent
import dev.caraalink.hub.core.DriveEventKind
import dev.caraalink.hub.core.DriveState
import dev.caraalink.hub.core.PerfRun
import dev.caraalink.hub.perf.PerfTracker
import dev.caraalink.hub.perf.SpeedFusion
import dev.caraalink.hub.report.HarshDetector
import dev.caraalink.hub.report.OverLimitMeter

/**
 * What the report and the performance screen learn from a drive (FEATURES-v3 F6/F7), without Android: feed it
 * every accepted GPS fix with the drive state it produced, and the phone's linear acceleration while moving.
 * It answers with the events and runs to store.
 */
class DriveInsights {
    data class Out(val events: List<DriveEvent> = emptyList(), val runs: List<PerfRun> = emptyList()) {
        val isEmpty: Boolean get() = events.isEmpty() && runs.isEmpty()
    }

    private val harsh = HarshDetector()
    private val over = OverLimitMeter()
    private val perf = PerfTracker()
    private val fusion = SpeedFusion()
    private var lat: Double? = null
    private var lon: Double? = null

    /** True when the phone sits firmly enough that sensor-filled speed is used between fixes. */
    val mounted: Boolean get() = fusion.mounted

    /** One GPS fix: [speedMps] is the fix's own Doppler speed, [state] the drive engine's view after it. */
    fun onFix(state: DriveState, speedMps: Float, atMs: Long): Out {
        lat = state.lat
        lon = state.lon
        val events = ArrayList<DriveEvent>(1)
        harsh.update(state.speedKmh, atMs)?.let { hit ->
            events += DriveEvent(0, atMs, hit.kind, hit.kmhPerS, lat, lon)
        }
        over.update(state.hasFix && state.overLimit, atMs)?.let { sec ->
            events += DriveEvent(0, atMs, DriveEventKind.OVER_LIMIT, sec, lat, lon)
        }
        val kmh = fusion.onGps(speedMps, atMs)
        return Out(events, perf.update(kmh, atMs))
    }

    /** One linear-acceleration sample (m/s², phone axes). Only fills the speed in between fixes once mounted. */
    fun onAccel(x: Float, y: Float, z: Float, atMs: Long): Out {
        val kmh = fusion.onAccel(x, y, z, atMs) ?: return EMPTY
        return Out(runs = perf.update(kmh, atMs))
    }

    /** The link went down: a stretch over the limit still open is closed. */
    fun end(atMs: Long): Out {
        harsh.reset()
        val sec = over.flush(atMs) ?: return EMPTY
        return Out(listOf(DriveEvent(0, atMs, DriveEventKind.OVER_LIMIT, sec, lat, lon)))
    }

    private companion object {
        val EMPTY = Out()
    }
}
