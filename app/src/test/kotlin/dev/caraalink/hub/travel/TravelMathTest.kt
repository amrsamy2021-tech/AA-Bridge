package dev.caraalink.hub.travel

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** U-TR-1: fuel needed, cost, tank, time, and which fuel and rest stop to suggest. Plain JVM. */
class TravelMathTest {
    private val line = Route(listOf(GeoPoint(30.0, 31.0), GeoPoint(30.0, 33.0)), RouteKind.ROAD, durationS = 7_200.0)

    private fun stop(kind: StopKind, km: Double, name: String = "$kind@$km") =
        RouteStop(kind, name, GeoPoint(30.0, 31.0), km * 1000, 50.0)

    @Test fun fuel_and_cost_for_the_distance() {
        assertEquals(16.0, TravelMath.litersFor(200.0, 8f), 1e-9)
        assertEquals(308.0, TravelMath.cost(16.0, 19.25f), 1e-9)
    }

    @Test fun consumption_prefers_the_log_when_sane() {
        assertEquals(Consumption(7.4f, true), TravelMath.consumption(7.4f, 8f))
        assertEquals(Consumption(8f, false), TravelMath.consumption(null, 8f))
        assertEquals(Consumption(8f, false), TravelMath.consumption(55f, 8f)) // broken log: ignored
    }

    @Test fun tank_from_last_full_fill_topups_and_gps_km() {
        val fills = listOf(
            FillRecord(atMs = 100, liters = 40f, full = true),
            FillRecord(atMs = 200, liters = 30f, full = true), // last full: tank = 50
            FillRecord(atMs = 300, liters = 5f, full = false), // +5
        )
        val trips = listOf(TripRecord(150, 999f), TripRecord(250, 100f), TripRecord(350, 50f)) // 150 km after the full fill
        val l = TravelMath.tankLiters(fills, trips, currentTripKm = 50f, capacityL = 50f, litersPer100 = 8f)!!
        // 50 + 5 - (100 + 50 + 50) km * 8 / 100 = 39
        assertEquals(39.0, l, 1e-9)
        assertEquals(78, TravelMath.percent(l, 50f))
        assertNull(TravelMath.tankLiters(fills.filter { !it.full }, trips, 0f, 50f, 8f))
        assertEquals(0.0, TravelMath.tankLiters(fills, listOf(TripRecord(250, 5_000f)), 0f, 50f, 8f)!!, 1e-9)
    }

    @Test fun eta_blends_router_and_own_speed_once_enough_was_driven() {
        val router = 25.0 // 90 km/h
        assertEquals(router, TravelMath.speedMps(router, tripKm = 5f, tripMinutes = 5f), 1e-9)
        // 60 km in 60 min = 16.67 m/s, blended: (25 + 16.67) / 2
        assertEquals((25.0 + 60_000.0 / 3_600) / 2, TravelMath.speedMps(router, 60f, 60f), 1e-9)
        assertEquals(60, TravelMath.minutes(90_000.0, 25.0))
    }

    @Test fun fuel_stop_is_the_last_one_above_the_reserve_when_the_tank_will_not_last() {
        val stops = listOf(stop(StopKind.FUEL, 0.2), stop(StopKind.FUEL, 40.0), stop(StopKind.FUEL, 120.0), stop(StopKind.FUEL, 180.0), stop(StopKind.REST, 60.0))
        // 20 L in a 50 L tank, 8 L/100: 10 L reserve (20 %) reached after 125 km; 200 km to go.
        val a = TravelMath.fuelAdvice(stops, hereM = 0.0, remainingM = 200_000.0, speedMps = 25.0, tankL = 20.0, capacityL = 50f, litersPer100 = 8f, reservePercent = 20)!!
        assertEquals(120_000.0, a.stop.alongM, 1e-9)
        assertTrue(a.due)
        assertEquals(21, a.tankPercentThere) // 20 - 9.6 = 10.4 L
        assertEquals(80, a.minutes)
    }

    @Test fun fuel_stop_is_just_the_next_one_when_the_tank_is_enough_or_unknown() {
        val stops = listOf(stop(StopKind.FUEL, 42.0), stop(StopKind.FUEL, 150.0))
        val enough = TravelMath.fuelAdvice(stops, 0.0, 200_000.0, 25.0, tankL = 45.0, capacityL = 50f, litersPer100 = 8f, reservePercent = 20)!!
        assertEquals(42_000.0, enough.stop.alongM, 1e-9)
        assertFalse(enough.due)
        assertEquals(83, enough.tankPercentThere)
        val unknown = TravelMath.fuelAdvice(stops, 0.0, 200_000.0, 25.0, tankL = null, capacityL = 50f, litersPer100 = 8f, reservePercent = 20)!!
        assertNull(unknown.tankPercentThere)
        assertFalse(unknown.due)
        // Already under the reserve: the very next station, due.
        val low = TravelMath.fuelAdvice(stops, 0.0, 200_000.0, 25.0, tankL = 6.0, capacityL = 50f, litersPer100 = 8f, reservePercent = 20)!!
        assertEquals(42_000.0, low.stop.alongM, 1e-9)
        assertTrue(low.due)
        // Stations behind the car or after the destination are never suggested.
        assertNull(TravelMath.fuelAdvice(stops, 160_000.0, 30_000.0, 25.0, 30.0, 50f, 8f, 20))
    }

    @Test fun rest_is_the_last_stop_before_two_hours_of_driving() {
        val stops = listOf(stop(StopKind.REST, 30.0), stop(StopKind.REST, 90.0), stop(StopKind.REST, 170.0), stop(StopKind.FUEL, 100.0))
        // 60 min already driven, 25 m/s: 60 min left = 90 km (+20 min slack = 120 km).
        val r = TravelMath.restAdvice(stops, hereM = 0.0, remainingM = 200_000.0, speedMps = 25.0, drivenMin = 60f)!!
        assertEquals(90_000.0, r.stop.alongM, 1e-9)
        assertFalse(r.due)
        // 1 h 45 driven: due, nearest suitable one.
        val due = TravelMath.restAdvice(stops, 0.0, 200_000.0, 25.0, drivenMin = 105f)!!
        assertEquals(30_000.0, due.stop.alongM, 1e-9)
        assertTrue(due.due)
        // No rest area at all: a fuel station stands in.
        val fuelOnly = TravelMath.restAdvice(listOf(stop(StopKind.FUEL, 50.0)), 0.0, 200_000.0, 25.0, 0f)!!
        assertEquals(StopKind.FUEL, fuelOnly.stop.kind)
    }

    @Test fun cameras_ahead_only() {
        val stops = listOf(stop(StopKind.CAMERA, 10.0), stop(StopKind.CAMERA, 50.0), stop(StopKind.CAMERA, 90.0))
        assertEquals(2, TravelMath.camerasAhead(stops, 20_000.0))
    }

    @Test fun weather_points_from_here_to_the_destination() {
        val pts = TravelMath.weatherPoints(line, hereGeomM = 0.0, speedMps = 25.0)
        assertEquals(4, pts.size)
        assertEquals(0, pts.first().second)
        assertEquals(line.geometryM, pts.last().first, 1e-6)
        assertEquals(TravelMath.minutes(line.geometryM, 25.0), pts.last().second)
    }

    @Test fun nearest_bundled_place_labels_a_point() {
        assertEquals("الإسكندرية", TravelMath.nearestPlace(GeoPoint(31.21, 29.93), TravelPlaces.EGYPT)?.name)
        assertNull(TravelMath.nearestPlace(GeoPoint(29.0, 28.0), TravelPlaces.EGYPT))
    }

    @Test fun recent_places_round_trip_and_come_first() {
        val home = Place("البيت | التجمع", GeoPoint(30.03, 31.47))
        val decoded = TravelPlaces.decode(TravelPlaces.encode(listOf(home, TravelPlaces.EGYPT[1])))
        assertEquals("البيت   التجمع", decoded[0].name)
        assertEquals(2, decoded.size)
        val picker = TravelPlaces.forPicker(decoded)
        assertEquals(decoded[0].name, picker[0].name)
        assertEquals(1, picker.count { it.name == TravelPlaces.EGYPT[1].name })
        assertTrue(TravelPlaces.decode("bad\nx|1|200\n|1|2").isEmpty())
        assertEquals(listOf("b", "a"), TravelPlaces.pushRecent(listOf(Place("a", GeoPoint(0.0, 0.0)), Place("b", GeoPoint(0.0, 0.0))), Place("b", GeoPoint(1.0, 1.0))).map { it.name })
    }
}
