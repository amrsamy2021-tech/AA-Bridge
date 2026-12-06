package dev.caraalink.hub.fatigue

import dev.caraalink.hub.core.FatigueReason
import dev.caraalink.hub.core.RestStopKind
import dev.caraalink.hub.road.Poi
import dev.caraalink.hub.road.RoadGeo
import dev.caraalink.hub.road.RoadIndex
import dev.caraalink.hub.road.TileData
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.LocalDateTime
import java.time.ZoneId

/** U-FT-1: 2 h 1 min with a 5 min stop → alert; with a 15 min stop → none. Night rule, snooze, dismiss. */
class FatigueMonitorTest {
    private val zone = ZoneId.of("Africa/Cairo")
    private val noon = LocalDateTime.of(2026, 12, 6, 12, 0).atZone(zone).toInstant().toEpochMilli()
    private val monitor = FatigueMonitor(zone = { zone })
    private var t = noon

    private fun drive(min: Int, moving: Boolean = true) {
        val end = t + min * 60_000L
        while (t < end) { monitor.tick(t, moving); t += 1_000 }
        monitor.tick(t, moving)
    }

    @Test fun long_drive_with_short_stop_alerts() {
        drive(60); drive(5, moving = false); drive(61)
        val a = monitor.alert!!
        assertEquals(FatigueReason.LONG_DRIVE, a.reason)
        assertEquals(121, a.drivingMinutes)
    }

    @Test fun real_rest_resets() {
        drive(60); drive(15, moving = false); drive(61)
        assertNull(monitor.alert)
        assertEquals(61, monitor.drivingMinutes)
    }

    @Test fun night_drive_alerts_after_45_min() {
        t = LocalDateTime.of(2026, 12, 6, 1, 0).atZone(zone).toInstant().toEpochMilli()
        drive(44)
        assertNull(monitor.alert)
        drive(2)
        assertEquals(FatigueReason.NIGHT_DRIVE, monitor.alert?.reason)
    }

    @Test fun evening_drive_is_not_night() {
        t = LocalDateTime.of(2026, 12, 6, 22, 0).atZone(zone).toInstant().toEpochMilli()
        drive(60)
        assertNull(monitor.alert)
    }

    @Test fun snooze_for_30_min_then_again() {
        drive(121)
        assertNotNull(monitor.alert)
        monitor.snooze(t)
        drive(29)
        assertNull(monitor.alert)
        drive(2)
        assertNotNull(monitor.alert)
    }

    @Test fun dismiss_quiets_until_rest_or_an_hour() {
        drive(121)
        monitor.dismiss(t)
        drive(59)
        assertNull(monitor.alert)
        drive(2)
        assertNotNull(monitor.alert)
    }

    @Test fun phone_asleep_gap_is_not_driving() {
        monitor.tick(t, true)
        t += 3 * 60 * 60_000L // three hours without ticks
        monitor.tick(t, true)
        assertNull(monitor.alert)
    }

    @Test fun rest_stop_prefers_rest_area_ahead() {
        val here = 30.0 to 31.0
        fun poi(id: Long, kind: RestStopKind, bearing: Double, m: Double) =
            RoadGeo.offset(here.first, here.second, bearing, m).let { (la, lo) -> Poi(id, kind, "p$id", la, lo) }
        val idx = RoadIndex(listOf(TileData(emptyList(), emptyList(), listOf(
            poi(1, RestStopKind.FUEL, 0.0, 5_000.0),
            poi(2, RestStopKind.REST_AREA, 5.0, 6_000.0),
            poi(3, RestStopKind.CAFE, 180.0, 1_000.0), // behind
        ))))
        val pick = RestStops.pick(idx, here.first, here.second, 0f)!!
        assertEquals(RestStopKind.REST_AREA, pick.kind)
        assertEquals(6_000.0, pick.distanceM.toDouble(), 10.0)
        assertEquals("p3", RestStops.pick(idx, here.first, here.second, 180f)!!.name)
        assertNull(RestStops.pick(RoadIndex.EMPTY, here.first, here.second, 0f))
    }
}
