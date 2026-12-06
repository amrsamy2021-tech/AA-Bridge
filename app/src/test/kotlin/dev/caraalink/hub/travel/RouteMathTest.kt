package dev.caraalink.hub.travel

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** Route geometry: lengths, projecting the car, points along it, the straight-line stand-in. */
class RouteMathTest {
    // Two legs east then north, ~96 km and ~111 km.
    private val route = Route(listOf(GeoPoint(30.0, 31.0), GeoPoint(30.0, 32.0), GeoPoint(31.0, 32.0)), RouteKind.ROAD, 7_200.0)

    @Test fun cumulative_lengths() {
        val c = route.cumulativeM
        assertEquals(0.0, c[0], 0.0)
        assertEquals(96_310.0, c[1], 500.0)
        assertEquals(c[1] + 111_195.0, c[2], 500.0)
        assertEquals(c[2], route.lengthM, 0.0)
    }

    @Test fun projects_the_car_onto_the_route() {
        val p = RouteMath.project(route, GeoPoint(30.01, 31.5)) // ~1.1 km north of the first leg, half way
        assertEquals(route.cumulativeM[1] / 2, p.alongM, 600.0)
        assertEquals(1_113.0, p.offsetM, 30.0)
        val corner = RouteMath.project(route, GeoPoint(30.5, 32.0))
        assertEquals(route.cumulativeM[1] + 55_600.0, corner.alongM, 600.0)
        assertEquals(0.0, corner.offsetM, 1.0)
    }

    @Test fun never_snaps_backwards_past_the_hint() {
        // Out and back on the same line: without the hint the return leg's point matches the first leg.
        val back = Route(listOf(GeoPoint(30.0, 31.0), GeoPoint(30.0, 32.0), GeoPoint(30.0, 31.0)), RouteKind.ROAD, 7_200.0)
        val p = GeoPoint(30.0, 31.2)
        assertTrue(RouteMath.project(back, p).alongM < back.cumulativeM[1])
        assertTrue(RouteMath.project(back, p, aheadOfM = back.cumulativeM[1] + 10_000).alongM > back.cumulativeM[1])
    }

    @Test fun point_at_a_distance() {
        val mid = RouteMath.pointAt(route, route.cumulativeM[1] / 2)
        assertEquals(30.0, mid.lat, 1e-9)
        assertEquals(31.5, mid.lon, 1e-3)
        assertEquals(route.end, RouteMath.pointAt(route, 1e9))
        assertEquals(route.start, RouteMath.pointAt(route, -5.0))
    }

    @Test fun samples_include_both_ends() {
        val s = RouteMath.sample(route, 10_000.0)
        assertEquals(route.start, s.first())
        assertEquals(route.end, s.last())
        assertTrue(s.size in 20..23)
    }

    @Test fun straight_line_is_longer_and_timed_at_cruise_speed() {
        val r = RouteMath.straightLine(GeoPoint(30.0444, 31.2357), GeoPoint(31.2001, 29.9187))
        assertEquals(RouteKind.STRAIGHT, r.kind)
        assertEquals(r.geometryM * TravelMath.STRAIGHT_DETOUR, r.lengthM, 50.0)
        assertEquals(r.lengthM / TravelMath.DEFAULT_SPEED_MPS, r.durationS, 1e-6)
        assertEquals(r.lengthM / 2, RouteMath.roadM(r, r.geometryM / 2), 1e-6)
    }
}
