package dev.caraalink.hub.perf

import dev.caraalink.hub.core.PerfKind
import dev.caraalink.hub.core.PerfRun
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.exp
import kotlin.math.ln

class PerfTest {

    /**
     * A small SUV's launch: v(t) = 160·(1 − e^(−t/τ)) km/h, with τ chosen so 100 km/h is reached at exactly 11.4 s.
     * Acceleration falls off with speed, like a real car, so straight-line interpolation is not trivially exact.
     */
    private val tau = -11.4 / ln(1 - 100.0 / 160.0)
    private fun v(tSec: Double) = (160 * (1 - exp(-tSec / tau))).toFloat()

    private fun runs(stepMs: Long, untilSec: Double, start: Long = 1_000_000, speed: (Double) -> Float): List<PerfRun> {
        val p = PerfTracker()
        val out = ArrayList<PerfRun>()
        // Two seconds standing at the lights first.
        for (k in 0..2) out += p.update(0f, start - 2_000 + k * 1_000L)
        var t = start
        while ((t - start) / 1000.0 <= untilSec) {
            out += p.update(speed((t - start) / 1000.0), t)
            t += stepMs
        }
        return out
    }

    /** U-PF-1: fixture → 11.4 s ± 0.3 from 1 Hz GPS, and closer from the 10 Hz fused speed. */
    @Test fun zeroToHundred() {
        val gps = runs(1_000, 30.0) { v(it) }.single { it.kind == PerfKind.ZERO_100 }
        assertEquals(11.4f, gps.result, 0.3f)
        assertEquals(0.3f, gps.accuracy, 0.01f)
        val fused = runs(100, 30.0) { v(it) }.single { it.kind == PerfKind.ZERO_100 }
        assertEquals(11.4f, fused.result, 0.05f)
        assertTrue(fused.curve.size in 40..80)
        assertEquals(0f, fused.curve.first().kmh, 0.5f)
        assertEquals(100f, fused.curve.last().kmh, 0.5f)
    }

    @Test fun quarterMileAndMidRange() {
        val all = runs(100, 40.0) { v(it) }
        val quarter = all.single { it.kind == PerfKind.QUARTER_MILE_400M }
        // Distance under v(t): 160/3.6·(t − τ(1 − e^(−t/τ))) = 400 m, solved numerically.
        var lo = 5.0
        var hi = 40.0
        repeat(60) {
            val mid = (lo + hi) / 2
            val d = 160 / 3.6 * (mid - tau * (1 - exp(-mid / tau)))
            if (d < 400) lo = mid else hi = mid
        }
        assertEquals(lo.toFloat(), quarter.result, 0.1f)
        val mid = all.single { it.kind == PerfKind.MID_80_120 }
        val t80 = -tau * ln(1 - 80.0 / 160.0)
        val t120 = -tau * ln(1 - 120.0 / 160.0)
        assertEquals((t120 - t80).toFloat(), mid.result, 0.1f)
    }

    @Test fun aRunThatLiftsOffIsDropped() {
        // Up to 70, a lift (traffic), then on to 100: not a clean 0–100.
        val all = runs(1_000, 30.0) { t -> if (t < 8) 9f * t.toFloat() else if (t < 10) 72f - 6f * (t - 8).toFloat() else 60f + 6f * (t - 10).toFloat() }
        assertFalse(all.any { it.kind == PerfKind.ZERO_100 })
    }

    @Test fun brakingDistance() {
        // Cruise at 110, then brake at 8 m/s² (0.8 g) from 100: s = v²/2a = 27.78² / 16 ≈ 48.2 m.
        val p = PerfTracker()
        val out = ArrayList<PerfRun>()
        var t = 0L
        repeat(5) { out += p.update(110f, t); t += 100 }
        out += p.update(100.4f, t); t += 100
        var vk = 100.4 / 3.6
        while (vk > 0) {
            vk = maxOf(0.0, vk - 0.8)
            out += p.update((vk * 3.6).toFloat(), t)
            t += 100
        }
        val brake = out.single { it.kind == PerfKind.BRAKE_100_0 }
        assertEquals(48.2f, brake.result, 1.5f)
    }

    /**
     * The fusion learns a tilted mount's forward axis from GPS and then tracks speed between 1 Hz fixes:
     * mid-second error under 1 km/h while the GPS-only value would be up to 2 s × accel behind.
     */
    @Test fun fusionLearnsTheMountAndFillsBetweenFixes() {
        val f = SpeedFusion()
        // Forward is mostly the phone's −z (lying back in a mount), a bit of y.
        val axis = doubleArrayOf(0.0, 0.42, -0.91)
        val accel = { t: Double -> if ((t / 8).toInt() % 2 == 0) 2.5 else -2.0 } // m/s², alternating pushes and brakes
        var speed = 5.0
        var worst = 0.0
        var t = 0.0
        val dt = 0.02
        var nextGps = 0.0
        var rng = 1L
        while (t < 120) {
            val a = accel(t)
            speed = (speed + a * dt).coerceAtLeast(0.0)
            // Sensor noise ±0.3 m/s², deterministic.
            rng = (rng * 6364136223846793005L + 1442695040888963407L)
            val n = ((rng ushr 33) % 600 - 300) / 1000.0
            val ms = (t * 1000).toLong()
            val out = f.onAccel((axis[0] * a + n).toFloat(), (axis[1] * a - n).toFloat(), (axis[2] * a + n / 2).toFloat(), ms)
            if (t >= nextGps) {
                f.onGps(speed.toFloat(), ms)
                nextGps += 1.0
            } else if (out != null && t > 60) {
                worst = maxOf(worst, kotlin.math.abs(out - speed * 3.6))
            }
            t += dt
        }
        assertTrue("mount learned", f.mounted)
        assertTrue("worst between fixes $worst km/h", worst < 1.0)
    }

    @Test fun handheldPhoneJustFollowsGps() {
        val f = SpeedFusion()
        var rng = 7L
        for (k in 0 until 2_000) {
            rng = (rng * 6364136223846793005L + 1442695040888963407L)
            val n = ((rng ushr 33) % 4000 - 2000) / 1000f
            f.onAccel(n, -n, n * 0.5f, k * 20L)
            if (k % 50 == 0) f.onGps(if ((k / 400) % 2 == 0) 10f else 14f, k * 20L)
        }
        assertFalse(f.mounted)
    }
}
