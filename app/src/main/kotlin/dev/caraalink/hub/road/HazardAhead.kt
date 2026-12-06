package dev.caraalink.hub.road

import dev.caraalink.hub.core.Hazard
import dev.caraalink.hub.core.HazardAhead
import kotlin.math.roundToInt

/**
 * Picks the hazard the car is driving towards (U-RD-2): in front of it (within [coneDeg] of its heading),
 * and, when the hazard has a travel direction, only for traffic going that way, so the camera for the
 * opposite carriageway stays quiet.
 */
class HazardFinder(
    private val coneDeg: Float = 30f,
    private val directionToleranceDeg: Float = 30f,
) {
    fun nearestAhead(lat: Double, lon: Double, bearingDeg: Float?, candidates: List<Hazard>, maxDistanceM: Double): HazardAhead? {
        bearingDeg ?: return null // standing still or no heading yet: "ahead" means nothing
        var best: HazardAhead? = null
        for (h in candidates) {
            val d = RoadGeo.distanceM(lat, lon, h.lat, h.lon)
            if (d > maxDistanceM) continue
            if (!appliesTo(h, bearingDeg)) continue
            // Very close the bearing to the point swings wildly; only reject clearly-behind ones there.
            val cone = if (d < CLOSE_M) 90f else coneDeg
            if (RoadGeo.angleDiff(bearingDeg, RoadGeo.bearingDeg(lat, lon, h.lat, h.lon)) > cone) continue
            if (best == null || d < best.distanceM) best = HazardAhead(h, d.roundToInt())
        }
        return best
    }

    /** True when the hazard watches traffic heading like the car (or both ways). */
    fun appliesTo(h: Hazard, bearingDeg: Float): Boolean {
        val dir = h.bearingDeg ?: return true
        return RoadGeo.angleDiff(dir, bearingDeg) <= directionToleranceDeg
    }

    private companion object { const val CLOSE_M = 40.0 }
}

/**
 * Says each hazard at most once per stage on each approach: [Stage.FAR] at the warning distance (default 500 m),
 * [Stage.NEAR] at [nearM] (200 m). Re-arms once the hazard has not been ahead for [forgetAfterMs], so GPS
 * jitter right at the camera never says it twice, but the drive home past the same camera does.
 */
class HazardAnnouncer(private val nearM: Int = 200, private val forgetAfterMs: Long = 60_000) {
    enum class Stage { FAR, NEAR }

    data class Announcement(val ahead: HazardAhead, val stage: Stage)

    private class Said(var stage: Stage, var seenMs: Long)

    /** Keyed by place, not id: a refresh that re-inserts the OSM cameras gives them new ids mid-drive. */
    private val said = HashMap<Pair<Long, Long>, Said>()

    private fun keyOf(h: Hazard) = Math.round(h.lat * 1e5) to Math.round(h.lon * 1e5)

    fun update(ahead: HazardAhead?, warnM: Int, nowMs: Long): Announcement? {
        said.values.removeAll { nowMs - it.seenMs > forgetAfterMs }
        ahead ?: return null
        val stage = when {
            ahead.distanceM <= nearM -> Stage.NEAR
            ahead.distanceM <= warnM -> Stage.FAR
            else -> return null
        }
        val before = said[keyOf(ahead.hazard)]
        if (before != null) {
            before.seenMs = nowMs
            // FAR after NEAR is the jitter at the camera itself; same stage twice is the same approach.
            if (before.stage == stage || before.stage == Stage.NEAR) return null
            before.stage = stage
        } else {
            // Entering straight at NEAR (short warning distance, late fix) says NEAR once, not both.
            said[keyOf(ahead.hazard)] = Said(stage, nowMs)
        }
        return Announcement(ahead, stage)
    }

    fun reset() = said.clear()
}
