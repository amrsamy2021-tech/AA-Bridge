package dev.caraalink.hub.road

import dev.caraalink.hub.core.Hazard
import dev.caraalink.hub.core.HazardKind
import dev.caraalink.hub.core.HazardSource
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Car test 4, road side: a steady limit, no duplicate pins, mapped bumps, and the old cache format. */
class CarTest4RoadTest {

    @Test fun limit_raises_at_once_but_drops_only_after_holding() {
        val s = LimitSmoother(holdMs = 5_000)
        assertNull(s.update(60, 0)) // first limit waits too: one GPS match is not a road yet
        assertNull(s.update(60, 4_999))
        assertEquals(60, s.update(60, 5_000))
        assertEquals(90, s.update(90, 6_000)) // higher: at once
        assertEquals(90, s.update(40, 7_000)) // a side street for a moment...
        assertEquals(90, s.update(90, 8_000)) // ...and back: never applied
        assertEquals(90, s.update(40, 9_000))
        assertEquals(90, s.update(40, 13_999))
        assertEquals(40, s.update(40, 14_000)) // held 5 s: applied
        assertEquals(40, s.update(null, 15_000)) // off the map for a moment keeps the last limit
        assertNull(s.update(null, 20_000))
        s.reset()
        assertNull(s.update(80, 21_000))
    }

    @Test fun limit_flapping_between_two_values_never_settles_on_the_lower() {
        val s = LimitSmoother(holdMs = 5_000)
        s.update(80, 0); s.update(80, 5_000)
        for (t in 6_000L..30_000L step 2_000) {
            assertEquals(80, s.update(if ((t / 2_000) % 2 == 0L) 60 else 80, t))
        }
    }

    private fun cam(id: Long, lat: Double, lon: Double, bearing: Float?) =
        Hazard(id, HazardKind.CAMERA, HazardSource.USER, lat, lon, bearing, null, 0, 0, null)

    @Test fun a_second_pin_on_the_same_spot_is_the_same_camera() {
        val here = cam(1, 30.0500, 31.2500, 90f)
        // ~30 m east, same way: the same camera.
        assertEquals(here, CameraPins.existing(30.0500, 31.2503, 80f, listOf(here)))
        // Same spot, opposite direction: a different camera.
        assertNull(CameraPins.existing(30.0500, 31.2500, 270f, listOf(here)))
        // ~100 m away: a different camera.
        assertNull(CameraPins.existing(30.0500, 31.2510, 90f, listOf(here)))
        // Unknown heading (parked) matches either way.
        assertEquals(here, CameraPins.existing(30.0500, 31.2500, null, listOf(here)))
        // Bumps never count.
        assertNull(CameraPins.existing(30.0500, 31.2500, 90f, listOf(here.copy(kind = HazardKind.BUMP))))
    }

    @Test fun osm_bumps_warn_from_the_first_drive() {
        val tile = TileData(emptyList(), emptyList(), emptyList(), bumps = listOf(OsmBump(601, 30.05, 31.25), OsmBump(601, 30.05, 31.25)))
        val index = RoadIndex(listOf(tile))
        val near = index.bumpsNear(30.05, 31.25, 30.0)
        assertEquals(1, near.size) // a bump on two tiles counts once
        assertTrue(BumpLearner.isConfirmed(near.single()))
        assertEquals(-601L, near.single().id)
        assertEquals(HazardSource.OSM, near.single().source)
    }

    @Test fun a_cache_file_from_before_bumps_reads_as_format_1() {
        val old = "C|7|30.000000|31.000000||\n"
        val t = TileCodec.decode(old)
        assertEquals(1, t.format)
        assertEquals(1, t.cameras.size)
        assertTrue(t.bumps.isEmpty())
        val now = TileCodec.decode(TileCodec.encode(t.copy(bumps = listOf(OsmBump(9, 30.1, 31.1)))))
        assertEquals(TileCodec.FORMAT, now.format)
        assertEquals(listOf(OsmBump(9, 30.1, 31.1)), now.bumps)
    }
}
