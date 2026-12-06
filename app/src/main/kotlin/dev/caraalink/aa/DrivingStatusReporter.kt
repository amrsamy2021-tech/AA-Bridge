package dev.caraalink.aa

/**
 * Sends [DrivingStatus] to Android Auto on the sensor channel. It reports as soon as the sensor channel opens,
 * without waiting for AA to ask (some phones never send SENSOR_MESSAGE_REQUEST type 13), again when AA does ask,
 * and on every [tick] when the value changed. Every step is logged so a car log shows which of these happened.
 * Pure logic over its lambdas, so it is unit tested; AaSessionProbe calls it from its receive loop.
 */
class DrivingStatusReporter(
    private val keyboard: () -> AaKeyboard,
    /** Current speed (km/h) and whether GPS has a fix; null while the Hub's drive source isn't running. */
    private val drive: () -> Pair<Float, Boolean>?,
    private val now: () -> Long,
    private val send: (status: Int) -> Unit,
    private val log: (String) -> Unit,
) {
    private val status = DrivingStatus()
    private var active = false
    private var requested = false
    private var openedAt = 0L
    private var warnedNoRequest = false

    /** The sensor channel was opened: report now, unasked. */
    fun onSensorChannelOpen() {
        log("driving_status: sensor channel open -- sending unsolicited")
        openedAt = now()
        activate()
    }

    /** AA sent SENSOR_MESSAGE_REQUEST for the driving-status sensor: report again, as an answer. */
    fun onRequested() {
        log("driving_status: AA requested sensor 13")
        requested = true
        activate()
    }

    /** Called every few seconds: report a change, and note once if AA never asked for the sensor. */
    fun tick() {
        if (!active) return
        if (!requested && !warnedNoRequest && now() - openedAt >= NO_REQUEST_NOTE_MS) {
            warnedNoRequest = true
            log("driving_status: AA has not requested sensor 13 after ${NO_REQUEST_NOTE_MS}ms (kept sending unsolicited)")
        }
        report()
    }

    private fun activate() {
        active = true
        status.reset()
        report()
    }

    private fun report() {
        val (speed, fix) = drive() ?: (0f to false)
        val mode = keyboard()
        val value = status.update(speed, fix, now(), mode) ?: return
        log("TX SENSOR_EVENT driving_status=$value keyboard=${mode.key} speed=$speed fix=$fix requested=$requested")
        send(value)
    }

    companion object {
        const val NO_REQUEST_NOTE_MS = 10_000L
    }
}
