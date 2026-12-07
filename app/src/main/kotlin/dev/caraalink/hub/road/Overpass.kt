package dev.caraalink.hub.road

import dev.caraalink.hub.core.RestStopKind
import org.json.JSONArray
import org.json.JSONObject
import java.util.Locale
import kotlin.math.roundToInt

/**
 * OpenStreetMap through the Overpass API (free, no key). Pure: builds the query for one tile and parses the
 * answer; [OverpassClient] does the I/O. U-RD-1.
 */
object Overpass {

    /** Public instances, tried in order. Both ask for ≤ 1 request every few seconds, which we keep to. */
    val ENDPOINTS = listOf(
        "https://overpass-api.de/api/interpreter",
        "https://overpass.private.coffee/api/interpreter",
    )

    private const val MAIN_ROADS = "^(motorway|trunk|primary|secondary|tertiary)(_link)?$"
    private const val BUMPS = "^(bump|hump|table|cushion|yes)$"
    private val BUMP_TAGS = setOf("bump", "hump", "table", "cushion", "yes")

    /**
     * Main roads (for the default limit by type), any road that has `maxspeed`, speed cameras, mapped speed
     * bumps, and places to rest (fuel, cafés, rest areas; areas come back as their centre). Small streets without a limit are left
     * out on purpose: they would make a Cairo tile ten times bigger and add nothing.
     */
    fun query(tile: TileKey): String {
        val bbox = String.format(Locale.US, "%.4f,%.4f,%.4f,%.4f", tile.south, tile.west, tile.north, tile.east)
        return """
            [out:json][timeout:90][bbox:$bbox];
            (way["highway"~"$MAIN_ROADS"];way["highway"]["maxspeed"];)->.roads;
            .roads out tags geom qt;
            (node["highway"="speed_camera"];node["traffic_calming"~"$BUMPS"];node["amenity"~"^(fuel|cafe)$"];node["highway"~"^(rest_area|services)$"];)->.pts;
            .pts out tags qt;
            (way["amenity"~"^(fuel|cafe)$"];way["highway"~"^(rest_area|services)$"];)->.areas;
            .areas out tags center qt;
        """.trimIndent()
    }

    /** Null when [body] is not an Overpass JSON answer (an HTML error page, a cut-off download). */
    fun parse(body: String): TileData? {
        val root = runCatching { JSONObject(body) }.getOrNull() ?: return null
        val elements = root.optJSONArray("elements") ?: return null
        val ways = ArrayList<RoadWay>()
        val cameras = ArrayList<Camera>()
        val pois = ArrayList<Poi>()
        val bumps = ArrayList<OsmBump>()
        for (i in 0 until elements.length()) {
            val e = elements.optJSONObject(i) ?: continue
            val tags = e.optJSONObject("tags") ?: continue
            val id = e.optLong("id")
            when (e.optString("type")) {
                "way" -> {
                    road(id, tags, e.optJSONArray("geometry"))?.let(ways::add)
                    poi(id, tags, e.optJSONObject("center"))?.let(pois::add)
                }
                "node" -> {
                    val lat = e.optDouble("lat")
                    val lon = e.optDouble("lon")
                    if (lat.isNaN() || lon.isNaN()) continue
                    if (tags.optString("highway") == "speed_camera") {
                        cameras += Camera(id, lat, lon, direction(tags.optString("direction")), maxspeedKmh(tags.optString("maxspeed")))
                    } else if (tags.optString("traffic_calming") in BUMP_TAGS) {
                        bumps += OsmBump(id, lat, lon)
                    } else {
                        poi(id, tags, e)?.let(pois::add)
                    }
                }
            }
        }
        return TileData(ways, cameras, pois, bumps)
    }

    private fun road(id: Long, tags: JSONObject, geometry: JSONArray?): RoadWay? {
        geometry ?: return null
        val cls = RoadClass.ofHighway(tags.optString("highway")) ?: return null
        val points = ArrayList<Pair<Double, Double>>(geometry.length())
        for (i in 0 until geometry.length()) {
            val p = geometry.optJSONObject(i) ?: continue // null entries = nodes outside the bbox
            points += p.optDouble("lat") to p.optDouble("lon")
        }
        if (points.size < 2) return null
        val limit = maxspeedKmh(tags.optString("maxspeed"))
            ?: maxspeedKmh(tags.optString("maxspeed:forward"))
        val oneway = tags.optString("oneway") in setOf("yes", "1", "true") || cls == RoadClass.MOTORWAY
        return RoadWay(id, cls, limit, oneway, points)
    }

    private fun poi(id: Long, tags: JSONObject, at: JSONObject?): Poi? {
        at ?: return null
        val kind = when {
            tags.optString("highway") in setOf("rest_area", "services") -> RestStopKind.REST_AREA
            tags.optString("amenity") == "cafe" -> RestStopKind.CAFE
            tags.optString("amenity") == "fuel" -> RestStopKind.FUEL
            else -> return null
        }
        val lat = at.optDouble("lat")
        val lon = at.optDouble("lon")
        if (lat.isNaN() || lon.isNaN()) return null
        val name = tags.optString("name:ar").ifBlank { tags.optString("name") }.ifBlank { tags.optString("brand") }
        return Poi(id, kind, name.takeIf { it.isNotBlank() }, lat, lon)
    }

    /** Implicit Egyptian limits (Traffic Law 66/1973 as amended): towns 60, rural 90, motorways 120 (km/h). */
    private val IMPLICIT = mapOf("urban" to 60, "rural" to 90, "trunk" to 100, "motorway" to 120)

    /**
     * `maxspeed` in km/h: "60", "60 mph", "EG:urban", "60;80" (first wins). Null for "none", "walk", "signals"
     * and anything else that is not a number we can trust.
     */
    fun maxspeedKmh(raw: String?): Int? {
        val v = raw?.trim()?.lowercase(Locale.US)?.substringBefore(';')?.trim().orEmpty()
        if (v.isEmpty()) return null
        if (':' in v) return IMPLICIT[v.substringAfter(':')]
        val mph = v.endsWith("mph")
        val n = v.removeSuffix("mph").removeSuffix("km/h").trim().toDoubleOrNull() ?: return null
        val kmh = if (mph) (n * 1.609344).roundToInt() else n.roundToInt()
        return kmh.takeIf { it in 5..200 }
    }

    private val CARDINAL = listOf("n", "nne", "ne", "ene", "e", "ese", "se", "sse", "s", "ssw", "sw", "wsw", "w", "wnw", "nw", "nnw")

    /** OSM `direction`: degrees ("90") or a compass point ("NE"). "forward"/"backward" need the way, so null. */
    fun direction(raw: String?): Float? {
        val v = raw?.trim()?.lowercase(Locale.US).orEmpty()
        if (v.isEmpty()) return null
        v.toFloatOrNull()?.let { return RoadGeo.normalize(it) }
        val i = CARDINAL.indexOf(v)
        return if (i >= 0) i * 22.5f else null
    }
}
