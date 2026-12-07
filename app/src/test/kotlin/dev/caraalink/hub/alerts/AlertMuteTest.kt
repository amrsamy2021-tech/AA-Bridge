package dev.caraalink.hub.alerts

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Car test 4: «سكوت ٣٠ ث» and «طوارئ» on the over-speed card. */
class AlertMuteTest {
    private var t = 1_000L
    private val mute = AlertMute { t }

    @Test fun snooze_lasts_thirty_seconds() {
        assertFalse(mute.overSpeedQuiet())
        mute.snoozeOverSpeed()
        assertTrue(mute.overSpeedQuiet())
        assertEquals(30, mute.state.value.snoozeLeftSec(t))
        t += 29_500
        assertEquals(1, mute.state.value.snoozeLeftSec(t))
        assertTrue(mute.overSpeedQuiet())
        t += 500
        assertFalse(mute.overSpeedQuiet())
        assertEquals(0, mute.state.value.snoozeLeftSec(t))
    }

    @Test fun emergency_until_turned_off_or_the_drive_ends() {
        mute.setEmergency(true)
        t += 3_600_000
        assertTrue(mute.emergency)
        assertTrue(mute.overSpeedQuiet())
        mute.setEmergency(false)
        assertFalse(mute.overSpeedQuiet())
        mute.setEmergency(true)
        mute.snoozeOverSpeed()
        mute.reset()
        assertFalse(mute.emergency)
        assertFalse(mute.overSpeedQuiet())
    }
}
