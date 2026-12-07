package dev.caraalink.hub.road

import androidx.test.ext.junit.runners.AndroidJUnit4
import dev.caraalink.hub.core.HazardKind
import dev.caraalink.hub.core.HazardSource
import dev.caraalink.hub.core.RestStopKind
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/** U-RD-1: Overpass JSON → offline tile; unknown tags ignored; the cache format round-trips. Robolectric for org.json. */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [34])
class RoadDataTest {
    private val body = javaClass.getResource("/fixtures/road/overpass_tile.json")!!.readText()

    @Test fun parses_roads_cameras_and_rest_stops() {
        val t = Overpass.parse(body)!!
        val ways = t.ways.associateBy { it.id }
        assertEquals(setOf(101L, 102L, 103L, 104L, 106L), ways.keys) // footway is not a road for cars
        assertEquals(90, ways.getValue(101).maxspeedKmh)
        assertEquals(RoadClass.TRUNK, ways.getValue(101).roadClass)
        assertEquals(120, ways.getValue(102).maxspeedKmh) // EG:motorway
        assertEquals(2, ways.getValue(102).points.size) // the null geometry entry is skipped
        assertTrue(ways.getValue(102).oneway) // motorways are one-way by definition
        assertNull(ways.getValue(103).maxspeedKmh)
        assertTrue(ways.getValue(103).oneway)
        assertEquals(48, ways.getValue(104).maxspeedKmh) // 30 mph
        assertNull(ways.getValue(106).maxspeedKmh) // "none"

        val cams = t.cameras.associateBy { it.osmId }
        assertEquals(setOf(201L, 202L, 203L), cams.keys)
        assertEquals(0f, cams.getValue(201).directionDeg)
        assertEquals(80, cams.getValue(201).limitKmh)
        assertEquals(180f, cams.getValue(202).directionDeg)
        assertNull(cams.getValue(203).directionDeg) // "forward" needs the way
        assertNull(cams.getValue(203).limitKmh)

        val pois = t.pois.associateBy { it.id }
        assertEquals(setOf(301L, 302L, 401L), pois.keys)
        assertEquals(RestStopKind.FUEL, pois.getValue(301).kind)
        assertEquals("Wataniya", pois.getValue(301).name)
        assertEquals("قهوة الطريق", pois.getValue(302).name) // Arabic name preferred
        assertEquals(RestStopKind.REST_AREA, pois.getValue(401).kind)
        assertEquals(30.09, pois.getValue(401).lat, 1e-9)

        // Car test 4: mapped bumps (a chicane is not one).
        assertEquals(listOf(601L, 602L), t.bumps.map { it.osmId })
        assertEquals(TileCodec.FORMAT, t.format)
    }

    @Test fun not_overpass_is_null() {
        assertNull(Overpass.parse("<html>rate limited</html>"))
        assertNull(Overpass.parse("{\"remark\": \"runtime error\"}"))
    }

    @Test fun cache_round_trips() {
        val t = Overpass.parse(body)!!
        val back = TileCodec.decode(TileCodec.encode(t))
        assertEquals(t.ways.map { it.copy(points = emptyList()) }, back.ways.map { it.copy(points = emptyList()) })
        for ((a, b) in t.ways.zip(back.ways)) {
            assertEquals(a.points.size, b.points.size)
            a.points.zip(b.points).forEach { (p, q) -> assertEquals(p.first, q.first, 1e-5); assertEquals(p.second, q.second, 1e-5) }
        }
        assertEquals(t.cameras, back.cameras)
        assertEquals(t.pois.map { it.id to it.kind }, back.pois.map { it.id to it.kind })
        assertEquals("قهوة الطريق", back.pois.first { it.id == 302L }.name)
        assertEquals(t.bumps, back.bumps)
        assertEquals(TileCodec.FORMAT, back.format)
    }

    @Test fun osm_cameras_become_osm_hazards() {
        val h = Overpass.parse(body)!!.cameras.first { it.osmId == 201L }.toHazard(nowMs = 5)
        assertEquals(HazardKind.CAMERA, h.kind)
        assertEquals(HazardSource.OSM, h.source)
        assertEquals(80, h.limitKmh)
        assertEquals(0f, h.bearingDeg)
        assertEquals("osm:201", h.note)
    }
}
