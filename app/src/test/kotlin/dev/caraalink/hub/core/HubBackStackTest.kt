package dev.caraalink.hub.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

// U-CS-3: BACK on a Hub sub-screen goes back; on Home it stays on Home.
class HubBackStackTest {

    @Test
    fun backFromSubScreenReturnsHome() {
        val nav = HubBackStack()
        nav.go(HubScreen.PRAYER)
        assertTrue(nav.back())
        assertEquals(HubScreen.HOME, nav.current.value)
    }

    @Test
    fun backOnHomeStaysOnHome() {
        val nav = HubBackStack()
        assertFalse(nav.back())
        assertEquals(HubScreen.HOME, nav.current.value)
        assertEquals(listOf(HubScreen.HOME), nav.screens)
    }

    @Test
    fun backWalksTheWholeWay() {
        val nav = HubBackStack()
        nav.go(HubScreen.TRIPS)
        nav.go(HubScreen.FUEL)
        assertTrue(nav.back())
        assertEquals(HubScreen.TRIPS, nav.current.value)
        assertTrue(nav.back())
        assertEquals(HubScreen.HOME, nav.current.value)
        assertFalse(nav.back())
    }

    @Test
    fun welcomeIsReplacedNotStacked() {
        val nav = HubBackStack(start = HubScreen.WELCOME)
        assertEquals(HubScreen.WELCOME, nav.current.value)
        nav.go(HubScreen.HOME)
        assertFalse("Welcome must not come back on BACK", nav.back())
        assertEquals(HubScreen.HOME, nav.current.value)
    }

    @Test
    fun reopeningAScreenMovesItToTheTop() {
        val nav = HubBackStack()
        nav.go(HubScreen.TRIPS)
        nav.go(HubScreen.FUEL)
        nav.go(HubScreen.TRIPS)
        assertEquals(listOf(HubScreen.HOME, HubScreen.FUEL, HubScreen.TRIPS), nav.screens)
    }

    @Test
    fun androidAutoTileCallsTheSessionOnce() {
        var opened = 0
        val nav = HubBackStack(onOpenAndroidAuto = { opened++ })
        nav.openAndroidAuto()
        assertEquals(1, opened)
        assertEquals(HubScreen.HOME, nav.current.value)
    }
}
