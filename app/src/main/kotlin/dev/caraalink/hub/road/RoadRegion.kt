package dev.caraalink.hub.road

import dev.caraalink.hub.drive.Geo

/**
 * "Amr's region" = the tiles his drives pass through, not all of Egypt (FEATURES-v3 F8). Recomputed from the
 * trip history before each weekly refresh, so a new regular route joins the offline data by itself.
 */
object RoadRegion {
    /** A full weekly refresh fetches at most this many tiles (about one Overpass call each). */
    const val MAX_TILES = 120
    const val STALE_MS = 7L * 24 * 60 * 60 * 1000

    /**
     * Tiles touched by [polylines] (Google-encoded, as Trip.polyline), most-driven first, capped at [max].
     * [around] (the car's position now) is always included with its 8 neighbours.
     */
    fun tilesFor(polylines: List<String>, around: Pair<Double, Double>?, max: Int = MAX_TILES): List<TileKey> {
        val counts = HashMap<TileKey, Int>()
        for (p in polylines) {
            for ((lat, lon) in Geo.decodePolyline(p)) counts.merge(TileKey.of(lat, lon), 1, Int::plus)
        }
        val here = around?.let { (lat, lon) -> TileKey.of(lat, lon).neighbours() }.orEmpty()
        val driven = counts.entries.sortedByDescending { it.value }.map { it.key }
        return (here + driven).distinct().take(max)
    }

    fun isStale(fetchedAtMs: Long?, nowMs: Long): Boolean = fetchedAtMs == null || nowMs - fetchedAtMs >= STALE_MS
}
