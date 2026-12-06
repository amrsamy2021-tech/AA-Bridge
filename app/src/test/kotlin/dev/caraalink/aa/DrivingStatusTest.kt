package dev.caraalink.aa

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class DrivingStatusTest {

    @Test
    fun stoppedOrNoFixAllowsTheKeyboard() {
        assertEquals(DrivingStatus.UNRESTRICTED, DrivingStatus.target(0f, true))
        assertEquals(DrivingStatus.UNRESTRICTED, DrivingStatus.target(4.9f, true))
        assertEquals(DrivingStatus.UNRESTRICTED, DrivingStatus.target(80f, false))
        assertEquals(DrivingStatus.NO_KEYBOARD_INPUT, DrivingStatus.target(5f, true))
        assertEquals(DrivingStatus.NO_KEYBOARD_INPUT, DrivingStatus.target(60f, true))
    }

    @Test
    fun firstValueIsSentAtOnce() {
        assertEquals(DrivingStatus.UNRESTRICTED, DrivingStatus().update(0f, true, 0))
        assertEquals(DrivingStatus.NO_KEYBOARD_INPUT, DrivingStatus().update(40f, true, 0))
    }

    @Test
    fun aChangeIsSentOnlyAfterItHolds() {
        val s = DrivingStatus(holdMs = 3_000)
        s.update(0f, true, 0)
        assertNull(s.update(30f, true, 1_000))           // started moving
        assertNull(s.update(30f, true, 3_500))           // not 3 s yet
        assertEquals(DrivingStatus.NO_KEYBOARD_INPUT, s.update(30f, true, 4_000))
        assertNull(s.update(30f, true, 9_000))           // unchanged
    }

    @Test
    fun stopAndGoDoesNotFlip() {
        val s = DrivingStatus(holdMs = 3_000)
        s.update(40f, true, 0)
        assertNull(s.update(2f, true, 1_000))            // brief stop
        assertNull(s.update(20f, true, 2_000))           // moving again: pending cleared
        assertNull(s.update(2f, true, 3_000))            // stop again: timer restarts
        assertNull(s.update(2f, true, 5_000))
        assertEquals(DrivingStatus.UNRESTRICTED, s.update(2f, true, 6_000))
    }

    @Test
    fun keyboardAnyTimeIsAlwaysUnrestricted() {
        assertEquals(DrivingStatus.UNRESTRICTED, DrivingStatus.target(120f, true, AaKeyboard.ALWAYS))
        assertEquals(DrivingStatus.NO_KEYBOARD_INPUT, DrivingStatus.target(120f, true, AaKeyboard.PARKED))
    }

    @Test
    fun resetReportsAgain() {
        val s = DrivingStatus()
        assertEquals(DrivingStatus.UNRESTRICTED, s.update(0f, true, 0))
        s.reset()
        assertEquals(DrivingStatus.UNRESTRICTED, s.update(0f, true, 1))
    }

    @Test
    fun keyboardSettingDefaultsToAnyTime() {
        assertEquals(AaKeyboard.ALWAYS, AaKeyboard.of(null))
        assertEquals(AaKeyboard.PARKED, AaKeyboard.of("parked"))
    }
}
