package dev.caraalink.hub.road

import dev.caraalink.hub.core.Hazard
import dev.caraalink.hub.core.HazardKind
import dev.caraalink.hub.core.HazardSource

/**
 * Learns speed bumps and potholes from jolts the phone feels (FEATURES-v3 F9, U-BM-1).
 *
 * Stored as LEARNED bump hazards. [Hazard.confirmations] = how many different drives hit it; it is only warned
 * about from [CONFIRM_TRIPS] on, so one pothole-shaped surprise never becomes a warning. "مش مطب" turns it into a
 * tombstone ([DISMISSED]) that swallows later hits instead of being learned again. The last drive's id sits in
 * [Hazard.note] as `trip:<id>` (learned rows have no user note).
 */
object BumpLearner {
    const val CONFIRM_TRIPS = 2
    const val DISMISSED = -1
    const val CLUSTER_M = 15.0
    private const val TRIP_PREFIX = "trip:"

    fun isConfirmed(h: Hazard) = h.kind == HazardKind.BUMP && h.confirmations >= CONFIRM_TRIPS

    /**
     * One jolt at (lat, lon) on drive [tripId]. Returns the row to save (new or updated), or null when nothing
     * changes (a second jolt on the same drive, or a dismissed bump).
     */
    fun onHit(lat: Double, lon: Double, tripId: Long, nowMs: Long, nearby: List<Hazard>): Hazard? {
        val hit = nearby.asSequence()
            .filter { it.kind == HazardKind.BUMP && it.source == HazardSource.LEARNED }
            .map { it to RoadGeo.distanceM(lat, lon, it.lat, it.lon) }
            .filter { it.second <= CLUSTER_M }
            .minByOrNull { it.second }
            ?.first
            ?: return Hazard(
                id = 0, kind = HazardKind.BUMP, source = HazardSource.LEARNED, lat = lat, lon = lon, bearingDeg = null,
                limitKmh = null, confirmations = 1, createdMs = nowMs, note = TRIP_PREFIX + tripId,
            )
        if (hit.confirmations <= DISMISSED) return null
        if (lastTrip(hit) == tripId) return null
        // Average the position, weighted by what we already know, so the bump settles on the real spot.
        val n = hit.confirmations.coerceAtLeast(1)
        return hit.copy(
            lat = (hit.lat * n + lat) / (n + 1),
            lon = (hit.lon * n + lon) / (n + 1),
            confirmations = n + 1,
            note = TRIP_PREFIX + tripId,
        )
    }

    /** "مش مطب": keep the row as a tombstone so the same spot is not learned again. */
    fun dismiss(h: Hazard): Hazard = h.copy(confirmations = DISMISSED)

    fun lastTrip(h: Hazard): Long? = h.note?.removePrefix(TRIP_PREFIX)?.toLongOrNull()
}
