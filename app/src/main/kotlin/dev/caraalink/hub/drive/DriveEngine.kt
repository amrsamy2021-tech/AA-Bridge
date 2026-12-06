package dev.caraalink.hub.drive

import dev.caraalink.hub.core.DriveState
import dev.caraalink.hub.core.ParkingSpot
import dev.caraalink.hub.core.Trip

/**
 * The whole drive logic, without Android: feed it fixes and clock ticks, read [state].
 * [LiveDriveSource] wraps it with the phone's location provider and the Room repositories.
 *
 * @param limitKmh current speed limit setting
 * @param litersPer100 measured consumption, or null when there are not two full fills yet
 * @param priceEgpPerL fuel price setting
 */
class DriveEngine(
    private val limitKmh: () -> Int = { 90 },
    private val litersPer100: () -> Float? = { null },
    private val priceEgpPerL: () -> Float = { 17.25f },
    private val fixLostAfterMs: Long = 5_000,
    private val parkedEndsTripMs: Long = 10 * 60_000,
) {
    /** What one step produced besides the new state. */
    data class Events(
        val alert: Boolean = false, val zeroTo100Sec: Float? = null, val finishedTrip: Trip? = null,
        /** True when the fix passed the filter and moved the state (a rejected fix changes nothing). */
        val accepted: Boolean = false,
    )

    /** What closing the session produced. */
    data class SessionEnd(val trip: Trip?, val parking: ParkingSpot?)

    private val filter = SpeedFilter()
    private val motion = MotionDetector()
    private val alert = SpeedAlert()
    val zeroTo100 = ZeroToHundred()
    private val trip = TripRecorder()

    private var sessionOn = false
    private var lastFixAtMs: Long? = null
    private var speedKmh = 0f
    private var bearing: Float? = null

    var state = DriveState()
        private set

    /** Link is up: start a trip right away (it is dropped later if the car never really moves). */
    fun startSession(nowMs: Long) {
        sessionOn = true
        motion.reset(nowMs)
        alert.reset()
        if (!trip.active) trip.begin(nowMs)
        publish(nowMs)
    }

    /** Link closed: the trip ends, and if the car is not moving its spot is the parking place. */
    fun endSession(nowMs: Long): SessionEnd {
        if (!sessionOn) return SessionEnd(null, null)
        sessionOn = false
        val endAt = motion.parkedSinceMs?.takeIf { !motion.moving } ?: nowMs
        val saved = trip.finish(endAt, litersPer100(), priceEgpPerL())
        val good = filter.lastGood
        val parking = if (good != null && !motion.moving) ParkingSpot(good.lat, good.lon, nowMs, null) else null
        publish(nowMs)
        return SessionEnd(saved, parking)
    }

    fun onFix(fix: GpsFix): Events {
        val acc = filter.offer(fix) ?: return Events()
        lastFixAtMs = fix.timeMs
        speedKmh = acc.speedKmh
        bearing = acc.bearingDeg ?: bearing
        val changed = motion.update(speedKmh, fix.timeMs)
        if (sessionOn && changed && motion.moving && !trip.active) trip.begin(fix.timeMs)
        if (sessionOn) trip.add(acc)
        val alerted = alert.update(speedKmh, limitKmh(), hasFix = true)
        val zero = zeroTo100.update(speedKmh, fix.timeMs)
        val finished = checkParkedTimeout(fix.timeMs)
        publish(fix.timeMs)
        return Events(alert = alerted, zeroTo100Sec = zero, finishedTrip = finished, accepted = true)
    }

    /** Called about once a second, so a lost signal and a long stop are noticed without new fixes. */
    fun tick(nowMs: Long): Events {
        val last = lastFixAtMs
        if (last != null && nowMs - last > fixLostAfterMs) {
            speedKmh = 0f
            alert.update(0f, limitKmh(), hasFix = false)
        }
        val finished = checkParkedTimeout(nowMs)
        publish(nowMs)
        return Events(finishedTrip = finished)
    }

    private fun checkParkedTimeout(nowMs: Long): Trip? {
        val since = motion.parkedSinceMs ?: return null
        if (!sessionOn || !trip.active || motion.moving) return null
        if (trip.km < 0.2f && trip.startMs >= since) return null // link-up trip that never moved: keep waiting
        return if (nowMs - since >= parkedEndsTripMs) trip.finish(since, litersPer100(), priceEgpPerL()) else null
    }

    private fun hasFix(nowMs: Long): Boolean = lastFixAtMs?.let { nowMs - it <= fixLostAfterMs } ?: false

    private fun publish(nowMs: Long) {
        val good = filter.lastGood
        val fix = hasFix(nowMs)
        state = DriveState(
            hasFix = fix,
            speedKmh = if (fix) speedKmh else 0f,
            lat = good?.lat, lon = good?.lon, bearing = bearing,
            moving = motion.moving, parkedSinceMs = if (motion.moving) null else motion.parkedSinceMs,
            tripKm = trip.km, tripMinutes = trip.minutes(nowMs), tripMaxKmh = trip.maxKmh,
            overLimit = fix && alert.over,
        )
    }
}
