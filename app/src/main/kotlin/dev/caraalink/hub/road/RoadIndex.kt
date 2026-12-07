package dev.caraalink.hub.road

import dev.caraalink.hub.core.Hazard
import dev.caraalink.hub.core.HazardKind
import kotlin.math.floor

/**
 * Immutable spatial index over the offline road data, rebuilt whenever a tile, a user camera or a bump changes.
 * Lookups run once per GPS fix, so they touch only the few grid cells around the car.
 */
class RoadIndex(
    tiles: Collection<TileData>,
    /** Cameras (OSM and the user's) and bumps from the hazard store. OSM cameras in [tiles] are not used here. */
    hazards: List<Hazard> = emptyList(),
) {
    /** One straight piece of a way. */
    class Segment(
        val way: RoadWay,
        val aLat: Double, val aLon: Double, val bLat: Double, val bLon: Double,
    )

    /** The road under the car. */
    data class Match(val way: RoadWay, val distanceM: Double, val headingDiff: Float)

    private val segments = HashMap<Long, MutableList<Segment>>()
    private val cams = HashMap<Long, MutableList<Hazard>>()
    private val bumpCells = HashMap<Long, MutableList<Hazard>>()
    private val restStops: List<Poi>

    val wayCount: Int

    init {
        var ways = 0
        val seenWays = HashSet<Long>()
        val pois = ArrayList<Poi>()
        for (t in tiles) {
            for (w in t.ways) {
                // A way that crosses tiles comes back from each of them: index it once.
                if (!seenWays.add(w.id)) continue
                ways++
                for (i in 0 until w.points.size - 1) {
                    val (aLat, aLon) = w.points[i]
                    val (bLat, bLon) = w.points[i + 1]
                    val s = Segment(w, aLat, aLon, bLat, bLon)
                    for (cell in cellsOf(aLat, aLon, bLat, bLon)) segments.getOrPut(cell) { ArrayList() } += s
                }
            }
            pois += t.pois
        }
        // Mapped OSM bumps (car test 4) sit with the learned ones; a bump on a tile edge comes back twice.
        val osmBumps = tiles.asSequence().flatMap { it.bumps }.distinctBy { it.osmId }.map { it.toHazard() }
        for (h in hazards.asSequence() + osmBumps) {
            val map = if (h.kind == HazardKind.CAMERA) cams else bumpCells
            map.getOrPut(cell(h.lat, h.lon)) { ArrayList() } += h
        }
        restStops = pois.distinctBy { it.id }
        wayCount = ways
    }

    /**
     * The way the car is driving on: the nearest segment within [maxDistanceM] whose direction matches the
     * car's heading (either way on two-way roads). Null off the known network or when the heading is unknown
     * and two roads are equally close.
     */
    fun matchRoad(lat: Double, lon: Double, bearingDeg: Float?, maxDistanceM: Double = 25.0, maxHeadingDiff: Float = 35f): Match? {
        var best: Match? = null
        for (s in segmentsNear(lat, lon)) {
            val hit = RoadGeo.toSegment(lat, lon, s.aLat, s.aLon, s.bLat, s.bLon)
            if (hit.distanceM > maxDistanceM) continue
            val diff = if (bearingDeg == null) 0f else {
                val along = RoadGeo.angleDiff(bearingDeg, hit.headingDeg)
                if (s.way.oneway) along else minOf(along, 180f - along)
            }
            if (diff > maxHeadingDiff) continue
            // Distance first; a well-aligned road wins over a slightly closer crossing street.
            val score = hit.distanceM + diff * 0.3
            val current = best
            if (current == null || score < current.distanceM + current.headingDiff * 0.3) best = Match(s.way, hit.distanceM, diff)
        }
        return best
    }

    /** Cameras within [radiusM] (grid-coarse: callers check the real distance). */
    fun camerasNear(lat: Double, lon: Double, radiusM: Double): List<Hazard> = near(cams, lat, lon, radiusM)

    /** Every learned bump nearby, pending ones too: [BumpLearner] needs them to cluster new hits. */
    fun bumpsNear(lat: Double, lon: Double, radiusM: Double): List<Hazard> = near(bumpCells, lat, lon, radiusM)

    /** Rest areas, cafés and fuel stations, nearest first, within [radiusM]. */
    fun restStopsNear(lat: Double, lon: Double, radiusM: Double): List<Pair<Poi, Double>> =
        restStops.asSequence()
            .map { it to RoadGeo.distanceM(lat, lon, it.lat, it.lon) }
            .filter { it.second <= radiusM }
            .sortedBy { it.second }
            .toList()

    private fun segmentsNear(lat: Double, lon: Double): Sequence<Segment> {
        val c = cellXY(lat, lon)
        return (-1..1).asSequence().flatMap { dx -> (-1..1).asSequence().map { dy -> key(c.first + dx, c.second + dy) } }
            .flatMap { segments[it].orEmpty().asSequence() }
            .distinct()
    }

    private fun <T> near(map: Map<Long, List<T>>, lat: Double, lon: Double, radiusM: Double): List<T> {
        val c = cellXY(lat, lon)
        val r = (radiusM / CELL_M).toInt() + 1
        val out = ArrayList<T>()
        for (dx in -r..r) for (dy in -r..r) map[key(c.first + dx, c.second + dy)]?.let(out::addAll)
        return out
    }

    private fun cellsOf(aLat: Double, aLon: Double, bLat: Double, bLon: Double): Set<Long> {
        val (ax, ay) = cellXY(aLat, aLon)
        val (bx, by) = cellXY(bLat, bLon)
        val out = HashSet<Long>()
        for (x in minOf(ax, bx)..maxOf(ax, bx)) for (y in minOf(ay, by)..maxOf(ay, by)) out += key(x, y)
        return out
    }

    private fun cell(lat: Double, lon: Double): Long = cellXY(lat, lon).let { key(it.first, it.second) }

    private fun cellXY(lat: Double, lon: Double) = floor(lon / CELL_DEG).toInt() to floor(lat / CELL_DEG).toInt()

    private fun key(x: Int, y: Int): Long = (x.toLong() shl 32) or (y.toLong() and 0xffffffffL)

    companion object {
        /** About 330 m: the 3x3 cells around the car always cover the 25 m road match. */
        private const val CELL_DEG = 0.003
        private const val CELL_M = 300.0

        val EMPTY = RoadIndex(emptyList())
    }
}
