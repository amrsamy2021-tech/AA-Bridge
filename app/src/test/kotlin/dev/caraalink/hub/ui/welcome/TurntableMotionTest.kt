package dev.caraalink.hub.ui.welcome

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Test

/** PLAN §8 rows 5, 27: the car loop is seamless, plays at the clip's own speed and blends between frames. */
class TurntableMotionTest {
    private val eps = 1e-4f

    @Test fun wrapKeepsPhaseInsideTheLoop() {
        assertEquals(0.25f, TurntableMotion.wrap(1.25f), eps)
        assertEquals(0.75f, TurntableMotion.wrap(-0.25f), eps)
        assertEquals(0f, TurntableMotion.wrap(1f), eps)
        assertEquals(0f, TurntableMotion.wrap(-1e-9f), eps)
    }

    @Test fun advanceFollowsTheClipLength() {
        assertEquals(0.5f, TurntableMotion.advance(0f, 2_000f, 4_000L), eps)
        assertEquals(0.1f, TurntableMotion.advance(0.9f, 800f, 4_000L), eps)
        assertEquals(0.3f, TurntableMotion.advance(0.3f, 16f, 0L), eps) // no length: stays put
    }

    @Test fun dragScrubsOneFramePerStep() {
        // 10 frames, 18 px per frame: 18 px right is one frame (0.1) forward; 36 px left is two back, wrapping.
        assertEquals(0.1f, TurntableMotion.drag(0f, 18f, 18f, 10), eps)
        assertEquals(0.8f, TurntableMotion.drag(0f, -36f, 18f, 10), eps)
        assertEquals(0.4f, TurntableMotion.drag(0.4f, 50f, 18f, 0), eps)
    }

    @Test fun mixBlendsNeighboursAndClosesTheLoop() {
        assertEquals(FrameMix(0, 1, 0f), TurntableMotion.mixAt(0f, 4))
        val mid = TurntableMotion.mixAt(0.375f, 4) // 1.5 frames in
        assertEquals(1, mid.from); assertEquals(2, mid.to); assertEquals(0.5f, mid.mix, eps)
        val end = TurntableMotion.mixAt(0.95f, 4) // last frame blends into the first
        assertEquals(3, end.from); assertEquals(0, end.to); assertEquals(0.8f, end.mix, eps)
        assertEquals(FrameMix(0, 0, 0f), TurntableMotion.mixAt(0.7f, 1))
    }

    @Test fun keptFramesSpreadEvenlyOverTheLoop() {
        val kept = TurntableMotion.keptFrames(145, 48) // the shipped 360
        assertEquals(48, kept.size)
        assertEquals(0, kept.first())
        assertEquals(141, kept.last())
        assertEquals(kept.size, kept.distinct().size)
        assertEquals(kept.toList(), kept.sorted())
        assertArrayEquals(intArrayOf(0, 1, 2), TurntableMotion.keptFrames(3, 48))
        assertEquals(0, TurntableMotion.keptFrames(0, 48).size)
    }
}
