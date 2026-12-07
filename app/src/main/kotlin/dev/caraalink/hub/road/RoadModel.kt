package dev.caraalink.hub.road

import dev.caraalink.hub.core.Hazard
import dev.caraalink.hub.core.HazardKind
import dev.caraalink.hub.core.HazardSource
import dev.caraalink.hub.core.RestStopKind
import kotlin.math.floor

// Offline road data (FEATURES-v3 F8). Plain Kotlin: no Android types, so the whole engine runs in JVM tests.

/** Road types that matter for a default limit. Order = how "big" the road is. */
enum class RoadClass(val osm: Set<String>, val defaultKmh: Int) {
    MOTORWAY(setOf("motorway"), 120),
    TRUNK(setOf("trunk"), 100),
    PRIMARY(setOf("primary"), 90),
    SECONDARY(setOf("secondary"), 80),
    TERTIARY(setOf("tertiary"), 60),
    LINK(setOf("motorway_link", "trunk_link", "primary_link", "secondary_link", "tertiary_link"), 60),
    URBAN(setOf("residential", "unclassified", "living_street", "service"), 40),
    ;

    companion object {
        private val byTag = entries.flatMap { c -> c.osm.map { it to c } }.toMap()
        fun ofHighway(tag: String?): RoadClass? = tag?.let(byTag::get)
    }
}

/** One OSM way, reduced to what limits need. [points] are (lat, lon) pairs. */
data class RoadWay(
    val id: Long,
    val roadClass: RoadClass,
    val maxspeedKmh: Int?,
    val oneway: Boolean,
    val points: List<Pair<Double, Double>>,
)

/** An OpenStreetMap speed camera. [directionDeg] = heading of the traffic it watches (null = both ways / unknown). */
data class Camera(val osmId: Long, val lat: Double, val lon: Double, val directionDeg: Float?, val limitKmh: Int?) {
    /** As a row for the hazard store; the store assigns the id. The OSM id stays in the note for debugging. */
    fun toHazard(nowMs: Long) = Hazard(
        id = 0, kind = HazardKind.CAMERA, source = HazardSource.OSM, lat = lat, lon = lon, bearingDeg = directionDeg,
        limitKmh = limitKmh, confirmations = 0, createdMs = nowMs, note = "osm:$osmId",
    )
}

data class Poi(val id: Long, val kind: RestStopKind, val name: String?, val lat: Double, val lon: Double)

/**
 * A speed bump mapped in OpenStreetMap (`traffic_calming` = bump / hump / table / cushion). Car test 4: learned
 * bumps need two drives, so these give warnings from the very first drive where the map has them.
 */
data class OsmBump(val osmId: Long, val lat: Double, val lon: Double) {
    /**
     * As a hazard for the index only (never stored): already confirmed, both directions, and a negative id so it
     * can never collide with a database row.
     */
    fun toHazard() = Hazard(
        id = -osmId, kind = HazardKind.BUMP, source = HazardSource.OSM, lat = lat, lon = lon, bearingDeg = null,
        limitKmh = null, confirmations = BumpLearner.CONFIRM_TRIPS, createdMs = 0, note = "osm:$osmId",
    )
}

/**
 * Everything one tile holds. [format] = the [TileCodec] version it was saved with; older tiles lack the OSM bumps
 * and are downloaded again.
 */
data class TileData(
    val ways: List<RoadWay>,
    val cameras: List<Camera>,
    val pois: List<Poi>,
    val bumps: List<OsmBump> = emptyList(),
    val format: Int = TileCodec.FORMAT,
) {
    companion object { val EMPTY = TileData(emptyList(), emptyList(), emptyList()) }
}

/**
 * A 0.1° x 0.1° cell (about 11 x 10 km in Egypt). Small enough for one quick Overpass call, big enough that a
 * drive across Cairo needs only a handful.
 */
data class TileKey(val x: Int, val y: Int) {
    val south: Double get() = y * SIZE_DEG
    val west: Double get() = x * SIZE_DEG
    val north: Double get() = south + SIZE_DEG
    val east: Double get() = west + SIZE_DEG

    /** Stable text form for storage, e.g. "312_300". */
    val id: String get() = "${x}_$y"

    fun neighbours(): List<TileKey> = (-1..1).flatMap { dx -> (-1..1).map { dy -> TileKey(x + dx, y + dy) } }

    companion object {
        const val SIZE_DEG = 0.1

        fun of(lat: Double, lon: Double) = TileKey(floor(lon / SIZE_DEG).toInt(), floor(lat / SIZE_DEG).toInt())

        fun parse(id: String): TileKey? {
            val (x, y) = id.split('_').takeIf { it.size == 2 } ?: return null
            return TileKey(x.toIntOrNull() ?: return null, y.toIntOrNull() ?: return null)
        }
    }
}
