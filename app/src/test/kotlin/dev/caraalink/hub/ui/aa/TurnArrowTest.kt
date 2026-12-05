package dev.caraalink.hub.ui.aa

import org.junit.Assert.assertEquals
import org.junit.Test

/** The text arrow the turn card falls back to when Maps sends no icon. */
class TurnArrowTest {
    @Test
    fun arrowFollowsTheInstruction() {
        assertEquals("↱", turnArrow("Turn right onto 90th Street North"))
        assertEquals("↱", turnArrow("انعطف يمينًا إلى شارع التسعين"))
        assertEquals("↰", turnArrow("Keep left toward Ring Road"))
        assertEquals("↰", turnArrow("انعطف يسارًا"))
        assertEquals("↶", turnArrow("Make a U-turn"))
        assertEquals("↑", turnArrow("Continue on Salah Salem"))
        assertEquals(TurnDir.LEFT, turnDir("Keep left toward Ring Road"))
    }
}
