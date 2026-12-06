package dev.caraalink.hub.ui.aa

import dev.caraalink.hub.core.HubCarRouting
import dev.caraalink.hub.core.HubSettings
import dev.caraalink.hub.core.HubSettings.AaLayout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assert.assertFalse
import org.junit.Test
import kotlin.math.abs

class AaLayoutsTest {

    @Test
    fun hubOffIsAlwaysPlain() {
        for (l in AaLayout.entries) {
            assertEquals(AaLayout.PLAIN, AaLayouts.active(HubSettings.Values(hubEnabled = false, aaLayout = l)))
            assertEquals(l, AaLayouts.active(HubSettings.Values(hubEnabled = true, aaLayout = l)))
        }
    }

    @Test
    fun splitGivesAndroidAuto880Of1280() {
        assertEquals(880, AaLayouts.splitAaWidth(1280))
        assertEquals(704, AaLayouts.splitAaWidth(1024))
        assertEquals(880 to 720, AaLayouts.aaArea(AaLayout.SPLIT, 1280, 720))
        assertEquals(1280 to 720, AaLayouts.aaArea(AaLayout.FULL_BAR, 1280, 720))
    }

    /** AA's content (frame minus margins) must have the shape of its part of the screen, or it gets squeezed. */
    @Test
    fun splitMarginsMatchTheAndroidAutoArea() {
        val cases = listOf(
            Triple(1920 to 1080, 1280, 720), Triple(1280 to 720, 1280, 720),
            Triple(1920 to 1080, 1024, 600), Triple(1920 to 1080, 1920, 720), Triple(1280 to 720, 1920, 720),
        )
        for ((video, cw, ch) in cases) {
            val (vw, vh) = video
            val (wm, hm) = AaLayouts.splitMargins(vw, vh, cw, ch)
            val (aw, ah) = AaLayouts.aaArea(AaLayout.SPLIT, cw, ch)
            val content = (vw - wm).toFloat() / (vh - hm)
            val target = aw.toFloat() / ah
            assert(abs(content - target) / target < 0.015f) { "$video on ${cw}x$ch: $content vs $target" }
        }
        assertEquals(600 to 0, AaLayouts.splitMargins(1920, 1080, 1280, 720))
        assertEquals(0 to 0, AaLayouts.splitMargins(1920, 1080, 0, 0)) // car size not known yet
    }

    @Test
    fun onlySplitChangesNeedAReconnect() {
        assertEquals(AaLayouts.Change.NONE, AaLayouts.change(null, AaLayout.SPLIT))
        assertEquals(AaLayouts.Change.NONE, AaLayouts.change(AaLayout.FULL_BAR, AaLayout.FULL_BAR))
        assertEquals(AaLayouts.Change.REDRAW, AaLayouts.change(AaLayout.FULL_BAR, AaLayout.PLAIN))
        assertEquals(AaLayouts.Change.REDRAW, AaLayouts.change(AaLayout.PLAIN, AaLayout.FULL_BAR))
        assertEquals(AaLayouts.Change.RECONNECT, AaLayouts.change(AaLayout.FULL_BAR, AaLayout.SPLIT))
        assertEquals(AaLayouts.Change.RECONNECT, AaLayouts.change(AaLayout.SPLIT, AaLayout.PLAIN))
    }

    /** U-CS-2 regression: HOME from Android Auto shows Hub Home and the AA session stays alive behind it. */
    @Test
    fun homeFromAndroidAutoKeepsTheSession() {
        assertEquals(
            HubCarRouting.KeyAction.HUB_HOME,
            HubCarRouting.onCarKey(hubEnabled = true, surface = HubCarRouting.Surface.AA, isHome = true, isBack = false),
        )
        assertFalse(HubCarRouting.stopAaOnSurfaceLoss(HubCarRouting.Surface.HUB))
        assertEquals(
            HubCarRouting.KeyAction.CLOSE_AA,
            HubCarRouting.onCarKey(hubEnabled = false, surface = HubCarRouting.Surface.AA, isHome = true, isBack = false),
        )
    }

    @Test
    fun switchGoesBetweenBarAndSplit() {
        assertEquals(AaLayout.SPLIT, AaLayouts.other(AaLayout.FULL_BAR))
        assertEquals(AaLayout.FULL_BAR, AaLayouts.other(AaLayout.SPLIT))
        assertEquals(AaLayouts.Change.RECONNECT, AaLayouts.change(AaLayout.FULL_BAR, AaLayouts.other(AaLayout.FULL_BAR)))
    }

    @Test
    fun barSideDefaultsToLeft() {
        assertEquals(AaBarSide.LEFT, AaBarSide.of(null))
        assertEquals(AaBarSide.LEFT, AaBarSide.of("nonsense"))
        assertEquals(AaBarSide.RIGHT, AaBarSide.of("right"))
    }

    @Test
    fun switchTapsAreDebouncedWhileOneRuns() {
        AaSwitch.reset()
        try {
            assertTrue(AaSwitch.tryBegin(10_000L))
            assertTrue(AaSwitch.busy(10_500L))
            // A second tap while the first switch runs, or right after it ended, does nothing.
            assertFalse(AaSwitch.tryBegin(11_000L))
            AaSwitch.done()
            assertFalse(AaSwitch.tryBegin(12_000L))
            assertTrue(AaSwitch.tryBegin(10_000L + AaSwitch.DEBOUNCE_MS))
            // Never stuck busy: the overlay gives up after its limit.
            assertFalse(AaSwitch.busy(10_000L + AaSwitch.DEBOUNCE_MS + AaSwitch.OVERLAY_MAX_MS))
        } finally {
            AaSwitch.reset()
        }
    }
}
