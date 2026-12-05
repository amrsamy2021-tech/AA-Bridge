package dev.caraalink.hub.core

import dev.caraalink.hub.core.HubCarRouting.FirstScreen
import dev.caraalink.hub.core.HubCarRouting.KeyAction
import dev.caraalink.hub.core.HubCarRouting.Surface
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class HubCarRoutingTest {

    // U-CS-1: with the Hub off every decision is the v1.3.0 one.
    @Test
    fun hubOffKeysCloseAndroidAutoLikeBefore() {
        for (surface in listOf(Surface.STATUS, Surface.AA)) {
            assertEquals(KeyAction.CLOSE_AA, HubCarRouting.onCarKey(false, surface, isHome = true, isBack = false))
            assertEquals(KeyAction.CLOSE_AA, HubCarRouting.onCarKey(false, surface, isHome = false, isBack = true))
            assertNull(HubCarRouting.onCarKey(false, surface, isHome = false, isBack = false))
        }
    }

    @Test
    fun hubOffFirstScreenAndExitAreUnchanged() {
        assertEquals(FirstScreen.OPEN_AA, HubCarRouting.firstScreen(false, startOnConnect = true, showSupportPage = false))
        assertEquals(FirstScreen.SUPPORT_PAGE, HubCarRouting.firstScreen(false, startOnConnect = true, showSupportPage = true))
        assertEquals(Surface.STATUS, HubCarRouting.afterAaClosed(false))
    }

    @Test
    fun hubOffSurfaceLossRuleMatchesV130() {
        // v1.3.0: stop when the new mode is not AA. With only STATUS and AA that is "is STATUS".
        assertTrue(HubCarRouting.stopAaOnSurfaceLoss(Surface.STATUS))
        assertFalse(HubCarRouting.stopAaOnSurfaceLoss(Surface.AA))
    }

    // U-CS-2: HOME while AA shows goes to Hub Home and keeps the AA session alive.
    @Test
    fun homeKeyFromAndroidAutoShowsHubHomeAndKeepsSession() {
        assertEquals(KeyAction.HUB_HOME, HubCarRouting.onCarKey(true, Surface.AA, isHome = true, isBack = false))
        assertFalse("AA must survive while the Hub is up", HubCarRouting.stopAaOnSurfaceLoss(Surface.HUB))
    }

    @Test
    fun backKeyFromAndroidAutoShowsTheHubWhereItWasLeft() {
        assertEquals(KeyAction.SHOW_HUB, HubCarRouting.onCarKey(true, Surface.AA, isHome = false, isBack = true))
        assertEquals(KeyAction.SHOW_HUB, HubCarRouting.onCarKey(true, Surface.STATUS, isHome = false, isBack = true))
    }

    @Test
    fun hubOnStartsOnWelcomeUnlessSupportPageOrTurnedOff() {
        assertEquals(FirstScreen.HUB_WELCOME, HubCarRouting.firstScreen(true, startOnConnect = true, showSupportPage = false))
        assertEquals(FirstScreen.OPEN_AA, HubCarRouting.firstScreen(true, startOnConnect = false, showSupportPage = false))
        assertEquals(FirstScreen.SUPPORT_PAGE, HubCarRouting.firstScreen(true, startOnConnect = true, showSupportPage = true))
        assertEquals(Surface.HUB, HubCarRouting.afterAaClosed(true))
    }

    // U-CS-2 with the back stack: whatever was open, HOME lands on Home with nothing behind it.
    @Test
    fun homeKeyClearsTheHubStack() {
        val nav = HubBackStack()
        nav.go(HubScreen.TRIPS)
        nav.go(HubScreen.FUEL)
        nav.go(HubScreen.HOME)
        assertEquals(listOf(HubScreen.HOME), nav.screens)
        assertEquals(HubScreen.HOME, nav.current.value)
    }

    // U-CS-3 (key side): BACK on the Hub pops the Hub's own stack.
    @Test
    fun backKeyOnHubPopsTheStack() {
        assertEquals(KeyAction.HUB_BACK, HubCarRouting.onCarKey(true, Surface.HUB, isHome = false, isBack = true))
        assertEquals(KeyAction.HUB_HOME, HubCarRouting.onCarKey(true, Surface.HUB, isHome = true, isBack = false))
    }
}
