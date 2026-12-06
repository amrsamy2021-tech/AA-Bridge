package dev.caraalink.hub.motion

import dev.caraalink.hub.core.MotionEvent
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/**
 * U-MO-1 on a synthetic drive at 50 Hz (a recorded CSV from Amr's phone replaces it after the first car test):
 * the phone sits tilted in a vent mount, so "down" is not the z axis; a bump and a hard brake are found,
 * cornering is not a hard brake, and shaking the phone in a hand finds nothing.
 */
class MotionEngineTest {
    private val engine = MotionEngine()
    private val events = ArrayList<MotionEvent>()
    private var t = 0L

    // Mount tilted 60° back: gravity mostly along +y and +z. Car forward is the phone's -z/+y mix.
    private val gravity = floatArrayOf(0f, 9.81f * sin(PI / 3).toFloat(), 9.81f * cos(PI / 3).toFloat())
    private val up = FloatArray(3) { gravity[it] / 9.81f }
    private val forward = floatArrayOf(0f, up[2], -up[1]) // perpendicular to gravity

    private fun run(ms: Long, speedKmh: Float, grav: (Long) -> FloatArray = { gravity }, lin: (Long) -> FloatArray) {
        val end = t + ms
        while (t < end) {
            if (t % 1_000 == 0L) engine.onSpeed(t, speedKmh(t, speedKmh))
            events += engine.onSample(t, lin(t), grav(t))
            t += 20
        }
    }

    private var speedFn: ((Long) -> Float)? = null
    private fun speedKmh(at: Long, fallback: Float) = speedFn?.invoke(at) ?: fallback

    private fun along(v: FloatArray, a: Float) = FloatArray(3) { v[it] * a }

    @Test fun mounted_drive_finds_bump_and_hard_brake_only() {
        // 3 s settle (mounted after 2 s), then smooth driving at 50 km/h.
        run(3_000, 50f) { floatArrayOf(0.05f, -0.03f, 0.02f) }
        assertEquals(listOf(true), events.filterIsInstance<MotionEvent.Mounted>().map { it.mounted })

        // A speed bump: 0.6 g up then down over ~200 ms.
        val bumpAt = t
        run(400, 50f) { at -> if (at - bumpAt < 200) along(up, if (at - bumpAt < 100) 6f else -5f) else FloatArray(3) }

        // Cornering at steady speed: 0.4 g sideways for 2 s (x axis), GPS speed constant: not a brake.
        run(2_000, 50f) { floatArrayOf(0.4f * 9.81f, 0f, 0f) }
        run(1_000, 50f) { FloatArray(3) }

        // Hard brake: 0.5 g backwards for 1.5 s while GPS speed falls 50 → 25 km/h.
        val brakeAt = t
        speedFn = { at -> 50f - (at - brakeAt) / 1_000f * 17f }
        run(1_500, 50f) { along(forward, -0.5f * 9.81f) }
        speedFn = null

        val found = events.filter { it !is MotionEvent.Mounted }
        assertEquals(2, found.size)
        val bump = found[0] as MotionEvent.Bump
        assertEquals(0.61f, bump.g, 0.02f)
        val brake = found[1] as MotionEvent.HardBrake
        assertTrue(brake.g in 0.45f..0.55f)
    }

    @Test fun too_slow_is_not_a_bump() {
        run(3_000, 8f) { FloatArray(3) }
        val at0 = t
        run(400, 8f) { at -> if (at - at0 < 100) along(up, 6f) else FloatArray(3) }
        assertTrue(events.none { it is MotionEvent.Bump })
    }

    @Test fun phone_in_hand_finds_nothing() {
        // The hand wobbles the phone ±25° around x every second, with big jolts in every direction.
        val wobble = { at: Long ->
            val a = (25 * sin(2 * PI * at / 1_000.0)).let { Math.toRadians(it) }
            floatArrayOf(0f, 9.81f * cos(a).toFloat(), 9.81f * sin(a).toFloat())
        }
        run(10_000, 50f, grav = wobble) { at -> floatArrayOf(4f * sin(at / 37.0).toFloat(), 5f * cos(at / 23.0).toFloat(), 6f * sin(at / 11.0).toFloat()) }
        assertTrue(events.none { it is MotionEvent.Bump || it is MotionEvent.HardBrake || it is MotionEvent.HardAccel })
        assertTrue(events.filterIsInstance<MotionEvent.Mounted>().none { it.mounted })
    }

    @Test fun picking_the_phone_up_unmounts_it() {
        run(3_000, 0f) { FloatArray(3) }
        val tilted = floatArrayOf(9.81f, 0f, 0f)
        run(500, 0f, grav = { tilted }) { FloatArray(3) }
        assertEquals(listOf(true, false), events.filterIsInstance<MotionEvent.Mounted>().map { it.mounted })
    }

    @Test fun hard_acceleration_needs_gps_to_agree() {
        run(3_000, 20f) { FloatArray(3) }
        val at0 = t
        speedFn = { at -> 20f + (at - at0) / 1_000f * 15f }
        run(1_500, 20f) { along(forward, 0.4f * 9.81f) }
        assertTrue(events.any { it is MotionEvent.HardAccel })
    }
}
