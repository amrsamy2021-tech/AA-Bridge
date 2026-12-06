package dev.caraalink.hub.road

import dev.caraalink.hub.core.Hazard
import dev.caraalink.hub.core.HazardKind
import dev.caraalink.hub.core.HazardSource
import dev.caraalink.hub.core.LimitSource
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

/** U-RD-2 (camera alerts) and the limit under the car. Plain JVM. */
class RoadEngineTest {
    // A straight two-way trunk road running north from (30.00, 31.30), 3 km long, limit 90 in OSM.
    private val start = 30.00 to 31.30
    private val roadPoints = (0..30).map { RoadGeo.offset(start.first, start.second, 0.0, it * 100.0) }
    private val trunk = RoadWay(1, RoadClass.TRUNK, 90, oneway = false, points = roadPoints)
    // A primary road without maxspeed, 2 km east, also north-south.
    private val east = (0..30).map { RoadGeo.offset(start.first, start.second + 0.02, 0.0, it * 100.0) }
    private val primary = RoadWay(2, RoadClass.PRIMARY, null, oneway = false, points = east)

    private fun at(m: Double) = RoadGeo.offset(start.first, start.second, 0.0, m)

    private fun camera(id: Long, alongM: Double, bearing: Float?, limit: Int? = 80) = at(alongM).let { (lat, lon) ->
        Hazard(id, HazardKind.CAMERA, HazardSource.OSM, lat, lon, bearing, limit, 0, 0, null)
    }

    private fun index(vararg hazards: Hazard) = RoadIndex(listOf(TileData(listOf(trunk, primary), emptyList(), emptyList())), hazards.toList())

    /** Drives [fromM]→[toM] along the trunk road at 25 m per fix, collecting what the engine says. */
    private fun drive(engine: RoadEngine, idx: RoadIndex, fromM: Double, toM: Double, s: RoadEngine.Settings = RoadEngine.Settings()):
        List<Pair<Int, HazardAnnouncer.Stage>> {
        val heading = if (toM > fromM) 0f else 180f
        val step = if (toM > fromM) 25.0 else -25.0
        val said = ArrayList<Pair<Int, HazardAnnouncer.Stage>>()
        var m = fromM
        var t = 0L
        while (if (step > 0) m <= toM else m >= toM) {
            val (lat, lon) = at(m)
            engine.onFix(lat, lon, heading, t, idx, s).sayCamera?.let { said += it.ahead.distanceM to it.stage }
            m += step
            t += 1_000
        }
        return said
    }

    @Test fun warns_once_at_500_and_once_at_200() {
        val said = drive(RoadEngine(), index(camera(10, 2_000.0, 0f)), 0.0, 2_600.0)
        assertEquals(listOf(HazardAnnouncer.Stage.FAR, HazardAnnouncer.Stage.NEAR), said.map { it.second })
        assertEquals(500.0, said[0].first.toDouble(), 25.0)
        assertEquals(200.0, said[1].first.toDouble(), 25.0)
    }

    @Test fun opposite_lane_camera_stays_quiet() {
        // The camera watches southbound traffic; we drive north past it.
        assertEquals(emptyList<Any>(), drive(RoadEngine(), index(camera(11, 2_000.0, 180f)), 0.0, 2_600.0))
        // Driving south it speaks.
        assertEquals(2, drive(RoadEngine(), index(camera(11, 2_000.0, 180f)), 2_900.0, 1_000.0).size)
    }

    @Test fun camera_without_direction_warns_both_ways() {
        assertEquals(2, drive(RoadEngine(), index(camera(12, 1_500.0, null)), 0.0, 2_000.0).size)
        assertEquals(2, drive(RoadEngine(), index(camera(12, 1_500.0, null)), 2_900.0, 1_000.0).size)
    }

    @Test fun camera_behind_is_ignored_and_card_shows_inside_warning_distance() {
        val engine = RoadEngine()
        val idx = index(camera(13, 1_000.0, 0f))
        val (lat, lon) = at(1_200.0)
        assertNull(engine.onFix(lat, lon, 0f, 0, idx, RoadEngine.Settings()).camera) // passed it
        val (lat2, lon2) = at(400.0)
        assertNull(engine.onFix(lat2, lon2, 0f, 0, idx, RoadEngine.Settings()).camera) // 600 m: not yet
        val (lat3, lon3) = at(600.0)
        val r = engine.onFix(lat3, lon3, 0f, 1_000, idx, RoadEngine.Settings())
        assertEquals(400.0, r.camera!!.distanceM.toDouble(), 2.0)
        assertEquals(80, r.camera!!.hazard.limitKmh)
    }

    @Test fun no_heading_no_alert() {
        val (lat, lon) = at(1_700.0)
        assertNull(RoadEngine().onFix(lat, lon, null, 0, index(camera(14, 2_000.0, null)), RoadEngine.Settings()).camera)
    }

    @Test fun settings_off_means_silence() {
        val r = drive(RoadEngine(), index(camera(15, 1_000.0, 0f)), 0.0, 1_500.0, RoadEngine.Settings(camerasOn = false))
        assertEquals(emptyList<Any>(), r)
    }

    @Test fun same_camera_speaks_again_on_the_next_drive_not_from_jitter() {
        val engine = RoadEngine()
        val idx = index(camera(16, 1_000.0, null))
        assertEquals(2, drive(engine, idx, 0.0, 1_100.0).size)
        // GPS jumps back 30 m right at the camera: nothing new.
        val (lat, lon) = at(980.0)
        assertNull(engine.onFix(lat, lon, 0f, 50_000, idx, RoadEngine.Settings()).sayCamera)
        // Much later (an hour), the same approach speaks again.
        val (lat2, lon2) = at(500.0)
        assertNotNull(engine.onFix(lat2, lon2, 0f, 3_600_000, idx, RoadEngine.Settings()).sayCamera)
    }

    @Test fun limit_from_osm_then_from_road_type() {
        val engine = RoadEngine()
        val idx = index()
        val (lat, lon) = at(500.0)
        val osm = engine.onFix(lat, lon, 0f, 0, idx, RoadEngine.Settings()).limit
        assertEquals(Limit(90, LimitSource.OSM), osm)

        val (eLat, eLon) = RoadGeo.offset(start.first, start.second + 0.02, 0.0, 500.0)
        // Needs two fixes in a row on the new road before switching (no flicker).
        assertEquals(osm, engine.onFix(eLat, eLon, 180f, 1_000, idx, RoadEngine.Settings()).limit)
        assertEquals(Limit(RoadClass.PRIMARY.defaultKmh, LimitSource.DEFAULT), engine.onFix(eLat, eLon, 180f, 2_000, idx, RoadEngine.Settings()).limit)
    }

    @Test fun limit_holds_through_a_short_gap_then_clears() {
        val engine = RoadEngine()
        val idx = index()
        val (lat, lon) = at(500.0)
        engine.onFix(lat, lon, 0f, 0, idx, RoadEngine.Settings())
        val (offLat, offLon) = RoadGeo.offset(lat, lon, 90.0, 400.0) // 400 m off any road
        assertEquals(90, engine.onFix(offLat, offLon, 0f, 10_000, idx, RoadEngine.Settings()).limit?.kmh)
        assertNull(engine.onFix(offLat, offLon, 0f, 20_000, idx, RoadEngine.Settings()).limit)
    }

    @Test fun road_type_defaults_are_editable() {
        val engine = RoadEngine(defaults = { if (it == RoadClass.PRIMARY) 70 else it.defaultKmh })
        val (lat, lon) = RoadGeo.offset(start.first, start.second + 0.02, 0.0, 500.0)
        assertEquals(Limit(70, LimitSource.DEFAULT), engine.onFix(lat, lon, 0f, 0, index(), RoadEngine.Settings()).limit)
    }

    @Test fun crossing_street_does_not_steal_the_match() {
        // An east-west residential street with maxspeed 30 crossing the trunk at 1 km.
        val (cLat, cLon) = at(1_000.0)
        val cross = RoadWay(3, RoadClass.URBAN, 30, false, listOf(RoadGeo.offset(cLat, cLon, 270.0, 200.0), RoadGeo.offset(cLat, cLon, 90.0, 200.0)))
        val idx = RoadIndex(listOf(TileData(listOf(trunk, cross), emptyList(), emptyList())))
        val (lat, lon) = at(1_005.0)
        assertEquals(1L, idx.matchRoad(lat, lon, 0f)!!.way.id)
        assertEquals(3L, idx.matchRoad(lat, lon, 90f)!!.way.id)
    }

    @Test fun oneway_road_is_not_matched_against_traffic() {
        val oneway = trunk.copy(id = 9, oneway = true)
        val idx = RoadIndex(listOf(TileData(listOf(oneway), emptyList(), emptyList())))
        val (lat, lon) = at(500.0)
        assertEquals(9L, idx.matchRoad(lat, lon, 0f)?.way?.id)
        assertNull(idx.matchRoad(lat, lon, 180f))
    }

    @Test fun way_split_across_tiles_is_indexed_once() {
        val t = TileData(listOf(trunk), emptyList(), emptyList())
        assertEquals(1, RoadIndex(listOf(t, t)).wayCount)
    }
}
