package dev.caraalink.hub.guest

import dev.caraalink.hub.core.HubScreen
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** C-GM-1 rules: locked screens, PIN hashing, 5 wrong tries → 30 s wait. */
class GuestLockTest {

    @Test fun policy() {
        listOf(HubScreen.HOME, HubScreen.SPEEDO, HubScreen.VIDEO, HubScreen.PRAYER, HubScreen.VOICE).forEach { assertTrue(GuestPolicy.allows(it)) }
        listOf(HubScreen.TRIPS, HubScreen.FUEL, HubScreen.MAINT, HubScreen.MESSAGES, HubScreen.WALLET).forEach { assertFalse(GuestPolicy.allows(it)) }
    }

    @Test fun pinIsSaltedAndNeverStoredPlain() {
        val a = GuestPin.hash("1234")
        val b = GuestPin.hash("1234")
        assertNotEquals(a, b)
        assertFalse(a.contains("1234"))
        assertTrue(GuestPin.matches(a, "1234"))
        assertFalse(GuestPin.matches(a, "4321"))
        assertFalse(GuestPin.matches("garbage", "1234"))
        assertFalse(GuestPin.isValid("12a4")); assertFalse(GuestPin.isValid("123"))
    }

    @Test fun fiveWrongTriesWaitThirtySeconds() {
        var now = 0L
        val pad = GuestUnlock(GuestPin.hash("2580")) { now }
        repeat(4) { assertEquals(GuestUnlock.Result.Wrong(4 - it), pad.tryPin("0000")) }
        assertEquals(GuestUnlock.Result.Wait(30), pad.tryPin("0000"))
        now += 10_000
        assertEquals(GuestUnlock.Result.Wait(20), pad.tryPin("2580")) // even the right PIN waits
        now += 20_000
        assertEquals(GuestUnlock.Result.Unlocked, pad.tryPin("2580"))
    }

    @Test fun noPinSavedUnlocksAnything() {
        assertEquals(GuestUnlock.Result.Unlocked, GuestUnlock(null) { 0 }.tryPin("9999"))
    }
}
