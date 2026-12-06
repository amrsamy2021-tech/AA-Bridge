package dev.caraalink.hub.ui.eq

import org.junit.Assert.assertEquals
import org.junit.Test

/** Touch → band and touch → dB on the curve (pure helpers behind the drag). */
class EqCurveMathTest {
    // 1000 px wide, 44/30 px side insets; 400 px tall, 22/36 px top/bottom insets.
    @Test fun touchPicksTheNearestBand() {
        assertEquals(0, curveBand(0f, 1000f, 44f, 30f))
        assertEquals(0, curveBand(44f, 1000f, 44f, 30f))
        assertEquals(9, curveBand(1000f, 1000f, 44f, 30f))
        assertEquals(5, curveBand(44f + 5 * (1000f - 74f) / 9, 1000f, 44f, 30f))
    }

    @Test fun touchHeightMapsToWholeDb() {
        assertEquals(12, curveDb(0f, 400f, 22f, 36f))
        assertEquals(0, curveDb(22f + (400f - 58f) / 2, 400f, 22f, 36f))
        assertEquals(-12, curveDb(400f, 400f, 22f, 36f))
    }
}
