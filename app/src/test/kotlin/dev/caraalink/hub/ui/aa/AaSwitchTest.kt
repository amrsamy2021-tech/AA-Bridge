package dev.caraalink.hub.ui.aa

import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class AaSwitchTest {

    @Before fun idle() = AaSwitch.reset()

    @After fun cleanUp() = AaSwitch.reset()

    @Test
    fun tapsAreIgnoredWhileASwitchRunsAndRightAfter() {
        assertTrue(AaSwitch.tryBegin(T0))
        assertTrue(AaSwitch.busy(T0 + 500))
        assertFalse(AaSwitch.tryBegin(T0 + 1_000))
        AaSwitch.done()
        assertFalse("still inside the debounce", AaSwitch.tryBegin(T0 + 2_000))
        assertTrue(AaSwitch.tryBegin(T0 + AaSwitch.DEBOUNCE_MS))
    }

    @Test
    fun overlayNeverSticks() {
        AaSwitch.tryBegin(T0)
        assertFalse(AaSwitch.busy(T0 + AaSwitch.OVERLAY_MAX_MS))
    }

    @Test
    fun phoneSideSwitchShowsTheOverlayOnce() {
        AaSwitch.markBusy(T0)
        AaSwitch.markBusy(T0 + 1_000)
        assertEquals("the first start counts", T0, AaSwitch.busySince.value)
        AaSwitch.done()
        assertEquals(AaSwitch.IDLE, AaSwitch.busySince.value)
    }

    private companion object {
        const val T0 = 100_000L
    }
}
