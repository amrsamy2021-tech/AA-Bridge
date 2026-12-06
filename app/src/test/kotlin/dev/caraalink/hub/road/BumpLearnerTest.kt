package dev.caraalink.hub.road

import dev.caraalink.hub.core.Hazard
import dev.caraalink.hub.core.HazardKind
import dev.caraalink.hub.core.HazardSource
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** U-BM-1: two hits on different drives within 15 m → one confirmed bump; a single hit stays pending. */
class BumpLearnerTest {
    private val store = ArrayList<Hazard>()
    private var nextId = 1L

    private fun hit(lat: Double, lon: Double, trip: Long) {
        BumpLearner.onHit(lat, lon, trip, nowMs = trip, nearby = store)?.let { h ->
            val id = if (h.id == 0L) nextId++ else h.id
            store.removeAll { it.id == id }
            store += h.copy(id = id)
        }
    }

    private val base = 30.05 to 31.25
    private fun near(m: Double) = RoadGeo.offset(base.first, base.second, 45.0, m)

    @Test fun single_hit_is_pending() {
        hit(base.first, base.second, trip = 1)
        val b = store.single()
        assertEquals(1, b.confirmations)
        assertEquals(HazardKind.BUMP, b.kind)
        assertEquals(HazardSource.LEARNED, b.source)
        assertFalse(BumpLearner.isConfirmed(b))
    }

    @Test fun same_drive_twice_is_still_one() {
        hit(base.first, base.second, trip = 1)
        near(5.0).let { (la, lo) -> hit(la, lo, trip = 1) }
        assertEquals(1, store.single().confirmations)
    }

    @Test fun two_drives_within_15m_confirm_one_bump() {
        hit(base.first, base.second, trip = 1)
        near(10.0).let { (la, lo) -> hit(la, lo, trip = 2) }
        val b = store.single()
        assertEquals(2, b.confirmations)
        assertTrue(BumpLearner.isConfirmed(b))
        // The position settles between the two hits.
        assertEquals(5.0, RoadGeo.distanceM(base.first, base.second, b.lat, b.lon), 0.5)
    }

    @Test fun farther_than_15m_is_another_bump() {
        hit(base.first, base.second, trip = 1)
        near(40.0).let { (la, lo) -> hit(la, lo, trip = 2) }
        assertEquals(2, store.size)
        assertTrue(store.none(BumpLearner::isConfirmed))
    }

    @Test fun not_a_bump_is_never_learned_again() {
        hit(base.first, base.second, trip = 1)
        near(3.0).let { (la, lo) -> hit(la, lo, trip = 2) }
        val dismissed = BumpLearner.dismiss(store.single())
        store.clear(); store += dismissed
        assertFalse(BumpLearner.isConfirmed(dismissed))
        assertNull(BumpLearner.onHit(base.first, base.second, 3, 3, store))
    }

    @Test fun user_cameras_are_not_bumps() {
        val cam = Hazard(5, HazardKind.CAMERA, HazardSource.USER, base.first, base.second, null, null, 0, 0, null)
        val h = BumpLearner.onHit(base.first, base.second, 1, 1, listOf(cam))!!
        assertEquals(0L, h.id) // a new bump, the camera is untouched
    }
}
