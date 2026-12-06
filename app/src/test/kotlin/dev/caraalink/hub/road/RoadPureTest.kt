package dev.caraalink.hub.road

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayInputStream

/** Plain-JVM parts of the road data: maxspeed and direction tags, tiles, region, GPX import, cache tolerance. */
class RoadPureTest {
    @Test fun maxspeed_values() {
        assertEquals(60, Overpass.maxspeedKmh("60"))
        assertEquals(60, Overpass.maxspeedKmh(" 60 km/h "))
        assertEquals(97, Overpass.maxspeedKmh("60 mph"))
        assertEquals(60, Overpass.maxspeedKmh("EG:urban"))
        assertEquals(90, Overpass.maxspeedKmh("EG:rural"))
        assertEquals(60, Overpass.maxspeedKmh("60;80"))
        assertNull(Overpass.maxspeedKmh("none"))
        assertNull(Overpass.maxspeedKmh("walk"))
        assertNull(Overpass.maxspeedKmh("EG:unknown"))
        assertNull(Overpass.maxspeedKmh("999"))
        assertNull(Overpass.maxspeedKmh(null))
    }

    @Test fun direction_values() {
        assertEquals(90f, Overpass.direction("90"))
        assertEquals(270f, Overpass.direction("-90"))
        assertEquals(45f, Overpass.direction("NE"))
        assertEquals(337.5f, Overpass.direction("nnw"))
        assertNull(Overpass.direction("forward"))
        assertNull(Overpass.direction(""))
    }

    @Test fun tile_keys() {
        val k = TileKey.of(30.0444, 31.2357)
        assertEquals(TileKey(312, 300), k)
        assertEquals("312_300", k.id)
        assertEquals(k, TileKey.parse(k.id))
        assertNull(TileKey.parse("bad"))
        assertTrue(30.0444 in k.south..k.north && 31.2357 in k.west..k.east)
        assertEquals(TileKey(-1, -1), TileKey.of(-0.05, -0.05))
        assertEquals(9, k.neighbours().toSet().size)
        assertTrue(Overpass.query(k).contains("[bbox:30.0000,31.2000,30.1000,31.3000]"))
    }

    @Test fun region_is_most_driven_tiles_plus_here() {
        val cairo = dev.caraalink.hub.drive.Geo.encodePolyline(listOf(30.05 to 31.25, 30.06 to 31.26, 30.07 to 31.27))
        val alex = dev.caraalink.hub.drive.Geo.encodePolyline(listOf(31.20 to 29.90))
        val tiles = RoadRegion.tilesFor(listOf(cairo, cairo, alex), around = 30.0 to 31.0, max = 11)
        assertEquals(11, tiles.size)
        assertEquals(TileKey.of(30.0, 31.0).neighbours().toSet(), tiles.take(9).toSet())
        assertEquals(TileKey.of(30.05, 31.25), tiles[9]) // most driven next
        assertTrue(RoadRegion.isStale(null, 0))
        assertFalse(RoadRegion.isStale(0, RoadRegion.STALE_MS - 1))
        assertTrue(RoadRegion.isStale(0, RoadRegion.STALE_MS))
    }

    @Test fun cache_skips_lines_it_cannot_read() {
        val t = TileCodec.decode("X|future|format\nW|1|NOPE|60|0|abc\nC|7|30.1|31.2||\nP|8|CAFE|30.0|31.0|\n")
        assertTrue(t.ways.isEmpty())
        assertEquals(listOf(Camera(7, 30.1, 31.2, null, null)), t.cameras)
        assertNull(t.pois.single().name)
    }

    @Test fun cache_escapes_the_separator_in_names() {
        val t = TileData(emptyList(), emptyList(), listOf(Poi(1, dev.caraalink.hub.core.RestStopKind.CAFE, "Cafe | Corner\nX", 30.0, 31.0)))
        assertEquals("Cafe / Corner X", TileCodec.decode(TileCodec.encode(t)).pois.single().name)
    }

    @Test fun gpx_waypoints_become_cameras() {
        val gpx = """
            <?xml version="1.0" encoding="UTF-8"?>
            <gpx version="1.1" creator="test" xmlns="http://www.topografix.com/GPX/1/1">
              <wpt lat="30.0561" lon="31.3001"><name>رادار ٨٠</name></wpt>
              <wpt lat="30.1" lon="31.4"><name>Camera #1234</name><desc>limit 60 km/h</desc></wpt>
              <wpt lat="30.2" lon="31.5"/>
              <wpt lat="999" lon="31.5"><name>bad</name></wpt>
              <trk><trkseg><trkpt lat="1" lon="1"/></trkseg></trk>
            </gpx>
        """.trimIndent()
        val pts = Gpx.readWaypoints(ByteArrayInputStream(gpx.toByteArray()))
        assertEquals(3, pts.size)
        assertEquals(Gpx.Point(30.0561, 31.3001, "رادار ٨٠", 80), pts[0])
        assertEquals(60, pts[1].limitKmh)
        assertNull(pts[2].name)
        assertTrue(Gpx.readWaypoints(ByteArrayInputStream("not xml".toByteArray())).isEmpty())
    }

    @Test fun gpx_refuses_external_entities() {
        val evil = """<?xml version="1.0"?><!DOCTYPE gpx [<!ENTITY x SYSTEM "file:///etc/passwd">]>
            <gpx><wpt lat="30" lon="31"><name>&x;</name></wpt></gpx>"""
        val pts = Gpx.readWaypoints(ByteArrayInputStream(evil.toByteArray()))
        assertTrue(pts.none { it.name.orEmpty().contains("root") })
    }
}
