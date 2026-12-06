package dev.caraalink.aa

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class DrivingStatusReporterTest {

    private var now = 0L
    private var keyboard = AaKeyboard.ALWAYS
    private var drive: Pair<Float, Boolean>? = 60f to true
    private val sent = mutableListOf<Int>()
    private val logs = mutableListOf<String>()
    private val reporter = DrivingStatusReporter({ keyboard }, { drive }, { now }, { sent += it }, { logs += it })

    @Test
    fun sendsUnaskedWhenTheChannelOpens() {
        reporter.onSensorChannelOpen()
        assertEquals(listOf(DrivingStatus.UNRESTRICTED), sent)
        assertTrue(logs.any { "unsolicited" in it })
    }

    @Test
    fun sendsAgainWhenAaAsks() {
        reporter.onSensorChannelOpen()
        reporter.onRequested()
        assertEquals(listOf(DrivingStatus.UNRESTRICTED, DrivingStatus.UNRESTRICTED), sent)
    }

    @Test
    fun nothingBeforeTheChannelOpens() {
        reporter.tick()
        assertTrue(sent.isEmpty())
    }

    @Test
    fun keyboardAnyTimeStaysUnrestrictedWhileDriving() {
        reporter.onSensorChannelOpen()
        now = 10_000
        reporter.tick()
        assertEquals(listOf(DrivingStatus.UNRESTRICTED), sent)
    }

    @Test
    fun parkedOnlyBlocksTheKeyboardOnceMovingHolds() {
        keyboard = AaKeyboard.PARKED
        drive = 0f to true
        reporter.onSensorChannelOpen()
        drive = 50f to true
        now = 1_000
        reporter.tick()
        now = 1_000 + DrivingStatus.HOLD_MS
        reporter.tick()
        assertEquals(listOf(DrivingStatus.UNRESTRICTED, DrivingStatus.NO_KEYBOARD_INPUT), sent)
    }

    @Test
    fun noDriveSourceMeansUnrestricted() {
        keyboard = AaKeyboard.PARKED
        drive = null
        reporter.onSensorChannelOpen()
        assertEquals(listOf(DrivingStatus.UNRESTRICTED), sent)
    }

    @Test
    fun notesOnceWhenAaNeverAsks() {
        reporter.onSensorChannelOpen()
        now = DrivingStatusReporter.NO_REQUEST_NOTE_MS
        reporter.tick()
        reporter.tick()
        assertEquals(1, logs.count { "has not requested" in it })
    }
}
