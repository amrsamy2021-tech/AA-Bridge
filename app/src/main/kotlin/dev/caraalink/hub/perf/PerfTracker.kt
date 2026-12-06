package dev.caraalink.hub.perf

import dev.caraalink.hub.core.PerfKind
import dev.caraalink.hub.core.PerfRun
import dev.caraalink.hub.core.SpeedSample
import kotlin.math.roundToLong

/**
 * Finds performance runs in the stream of speeds (FEATURES-v3 F7, U-PF-1): 0–100 km/h and 400 m from a standstill,
 * 80–120 km/h, and the braking distance from 100 km/h to a stop. Works on raw 1 Hz GPS speed or on the 10 Hz
 * [SpeedFusion] output; crossings are interpolated between samples, so the times are good to a few tenths.
 *
 * A run only counts when it is one clean push: if the speed falls more than [dropKmh] below the run's peak
 * (traffic, a gear change that went wrong) it is dropped, never stored as a slow time.
 */
class PerfTracker(
    private val restKmh: Float = 1.5f,
    private val dropKmh: Float = 4f,
    private val maxBufferMs: Long = 75_000,
    private val maxCurvePoints: Int = 80,
) {
    private class Pt(val t: Double, val v: Float, val d: Double)

    private val buf = ArrayDeque<Pt>()
    private var restT: Double? = null
    private var zeroDone = false
    private var quarterDone = false
    private var from80: Double? = null
    private var brakeFrom: Double? = null

    /** Feeds one sample; returns the runs this sample finished (usually none). [atMs] must increase. */
    fun update(kmh: Float, atMs: Long): List<PerfRun> {
        val t = atMs.toDouble()
        val prev = buf.lastOrNull()
        if (prev != null && t <= prev.t) return emptyList()
        val d = if (prev == null) 0.0 else prev.d + (prev.v + kmh) / 2.0 / 3.6 * ((t - prev.t) / 1000.0)
        val p = Pt(t, kmh, d)
        buf.addLast(p)
        while (buf.size > 2 && t - buf.first().t > maxBufferMs) buf.removeFirst()

        val out = ArrayList<PerfRun>(1)
        if (kmh <= restKmh) {
            restT = t
            zeroDone = false
            quarterDone = false
        }
        if (prev == null) return out

        restT?.let { rest ->
            if (!zeroDone && prev.v < 100f && kmh >= 100f) {
                zeroDone = true
                val end = cross(prev, p, 100f)
                run(PerfKind.ZERO_100, launch(rest), end, maxSec = 40.0)?.let(out::add)
            }
            if (!quarterDone && prev.d - distAt(rest) < 400.0 && d - distAt(rest) >= 400.0) {
                quarterDone = true
                val target = distAt(rest) + 400.0
                val end = prev.t + (p.t - prev.t) * ((target - prev.d) / (p.d - prev.d))
                run(PerfKind.QUARTER_MILE_400M, launch(rest), end, maxSec = 60.0)?.let(out::add)
            }
            if (t - rest > 65_000) restT = null
        }

        if (kmh < 78f) from80 = null else if (prev.v < 80f && kmh >= 80f) from80 = cross(prev, p, 80f)
        from80?.let { start ->
            if (prev.v < 120f && kmh >= 120f) {
                from80 = null
                run(PerfKind.MID_80_120, start, cross(prev, p, 120f), maxSec = 30.0)?.let(out::add)
            }
        }

        if (prev.v >= 100f && kmh < 100f) brakeFrom = cross(prev, p, 100f)
        brakeFrom?.let { start ->
            if (kmh > 101f || t - start > MAX_BRAKE_MS) {
                brakeFrom = null
            } else if (kmh <= restKmh) {
                brakeFrom = null
                brakeRun(start, t)?.let(out::add)
            }
        }
        return out
    }

    /**
     * When the car really started to roll after the rest sample at [rest]: the first two moving samples' speed
     * line traced back to zero. Never before the car was seen standing (a sample at about 0 km/h), and at most one
     * sample interval before [rest] when that sample was already creeping.
     */
    private fun launch(rest: Double): Double {
        val restPt = buf.lastOrNull { it.t <= rest } ?: return rest
        val moving = buf.filter { it.t > rest }
        if (moving.size < 2) return rest
        val (q1, q2) = moving
        val lower = if (restPt.v <= STILL_KMH) rest else rest - (q1.t - rest)
        val est = if (q2.v > q1.v) q1.t - q1.v * (q2.t - q1.t) / (q2.v - q1.v) else rest
        return est.coerceIn(lower, q1.t)
    }

    /** Time at which the speed crosses [kmh] between [a] and [b], linearly. */
    private fun cross(a: Pt, b: Pt, kmh: Float): Double =
        if (b.v == a.v) b.t else a.t + (b.t - a.t) * ((kmh - a.v) / (b.v - a.v)).toDouble().coerceIn(0.0, 1.0)

    private fun speedAt(t: Double): Float {
        val b = buf.firstOrNull { it.t >= t } ?: return buf.last().v
        val a = buf.lastOrNull { it.t <= t } ?: return b.v
        return if (b.t == a.t) a.v else (a.v + (b.v - a.v) * ((t - a.t) / (b.t - a.t))).toFloat()
    }

    private fun distAt(t: Double): Double {
        val b = buf.firstOrNull { it.t >= t } ?: return buf.last().d
        val a = buf.lastOrNull { it.t <= t } ?: return b.d
        if (b.t == a.t) return a.d
        // Distance under a straight speed line from a to t.
        val vt = speedAt(t)
        return a.d + (a.v + vt) / 2.0 / 3.6 * ((t - a.t) / 1000.0)
    }

    private fun inside(from: Double, to: Double) = buf.filter { it.t > from && it.t < to }

    private fun run(kind: PerfKind, from: Double, to: Double, maxSec: Double): PerfRun? {
        val sec = (to - from) / 1000.0
        if (sec <= 0.5 || sec > maxSec) return null
        var peak = 0f
        for (q in inside(from, to)) {
            peak = maxOf(peak, q.v)
            if (q.v < peak - dropKmh) return null
        }
        return PerfRun(0, to.roundToLong(), kind, sec.toFloat(), accuracy(from, to).toFloat(), curve(from, to))
    }

    private fun brakeRun(from: Double, to: Double): PerfRun? {
        val pts = inside(from, to)
        // A real stop only: the speed never climbs back more than dropKmh on the way down.
        var low = 100f
        for (q in pts) {
            low = minOf(low, q.v)
            if (q.v > low + dropKmh) return null
        }
        val metres = distAt(to) - distAt(from)
        val acc = accuracy(from, to) * (100.0 / 3.6) / 2.0
        return PerfRun(0, to.roundToLong(), PerfKind.BRAKE_100_0, metres.toFloat(), acc.toFloat(), curve(from, to))
    }

    /** About a third of the widest gap between samples in the run, never under 0.1 s: 1 Hz GPS gives ±0.3 s. */
    private fun accuracy(from: Double, to: Double): Double {
        val ts = listOf(from) + inside(from, to).map { it.t } + to
        val gap = ts.zipWithNext { a, b -> b - a }.maxOrNull() ?: 0.0
        return maxOf(0.1, gap / 1000.0 * 0.3)
    }

    private fun curve(from: Double, to: Double): List<SpeedSample> {
        val pts = listOf(SpeedSample(0, speedAt(from))) +
            inside(from, to).map { SpeedSample((it.t - from).roundToLong(), it.v) } +
            SpeedSample((to - from).roundToLong(), speedAt(to))
        if (pts.size <= maxCurvePoints) return pts
        val step = (pts.size - 1).toDouble() / (maxCurvePoints - 1)
        return (0 until maxCurvePoints).map { pts[(it * step).toInt().coerceAtMost(pts.lastIndex)] }
    }

    companion object {
        private const val MAX_BRAKE_MS = 10_000.0
        private const val STILL_KMH = 0.5f
    }
}
