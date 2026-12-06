package dev.caraalink.hub.travel

import dev.caraalink.hub.drive.Geo
import org.json.JSONArray
import org.json.JSONObject
import java.net.URLEncoder
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * One HTTP call. GET when [form] is null, else a form POST (`application/x-www-form-urlencoded`).
 * The clients below only build requests and parse answers; the Android module does the I/O.
 */
data class HttpRequest(val url: String, val form: String? = null)

/** Polite identification for the free public services (no personal data). */
const val TRAVEL_USER_AGENT = "AA-Bridge-plus/2 (travel mode; personal use)"

/** OSRM public demo router: driving route as an encoded polyline. Fair use: one request per trip and reroute. */
object OsrmClient {
    private const val BASE = "https://router.project-osrm.org/route/v1/driving/"

    fun request(from: GeoPoint, to: GeoPoint): HttpRequest = HttpRequest(
        BASE + "%.5f,%.5f;%.5f,%.5f".format(Locale.US, from.lon, from.lat, to.lon, to.lat) +
            "?overview=full&geometries=polyline&alternatives=false&steps=false",
    )

    /** Null when the answer is not a usable OSRM route. */
    fun parse(body: String): Route? = runCatching {
        val o = JSONObject(body)
        if (o.optString("code") != "Ok") return null
        val r = o.getJSONArray("routes").getJSONObject(0)
        val pts = Geo.decodePolyline(r.getString("geometry")).map { (la, lo) -> GeoPoint(la, lo) }
        if (pts.size < 2) return null
        Route(pts, RouteKind.ROAD, r.getDouble("duration"), lengthM = r.getDouble("distance"))
    }.getOrNull()
}

/**
 * Overpass (OpenStreetMap): fuel stations, rest stops and speed cameras in a corridor along the route,
 * in one request. The corridor is the route sampled every few km, used as an `around` line.
 */
object OverpassClient {
    private const val URL = "https://overpass-api.de/api/interpreter"
    /** Keeps the query small: at most this many corridor points. */
    private const val MAX_POINTS = 220
    const val FUEL_RADIUS_M = 700
    const val REST_RADIUS_M = 400
    const val CAMERA_RADIUS_M = 60

    fun request(route: Route): HttpRequest {
        val step = (route.geometryM / MAX_POINTS).coerceAtLeast(2_000.0)
        val line = RouteMath.sample(route, step).joinToString(",") { "%.5f,%.5f".format(Locale.US, it.lat, it.lon) }
        val q = """
            [out:json][timeout:40];
            (
              nwr["amenity"="fuel"](around:$FUEL_RADIUS_M,$line);
              nwr["highway"~"^(services|rest_area)$"](around:$REST_RADIUS_M,$line);
              nwr["amenity"~"^(cafe|restaurant|fast_food)$"](around:$REST_RADIUS_M,$line);
              node["highway"="speed_camera"](around:$CAMERA_RADIUS_M,$line);
            );
            out center tags;
        """.trimIndent()
        return HttpRequest(URL, "data=" + URLEncoder.encode(q, "UTF-8"))
    }

    /** Points of interest in the answer; unknown or broken elements are skipped. Null when it is not Overpass JSON. */
    fun parse(body: String): List<Poi>? = runCatching {
        val els = JSONObject(body).getJSONArray("elements")
        (0 until els.length()).mapNotNull { i -> poiOf(els.getJSONObject(i)) }
    }.getOrNull()

    private fun poiOf(e: JSONObject): Poi? {
        val tags = e.optJSONObject("tags") ?: return null
        val kind = when {
            tags.optString("highway") == "speed_camera" -> StopKind.CAMERA
            tags.optString("amenity") == "fuel" -> StopKind.FUEL
            tags.optString("highway") in setOf("services", "rest_area") -> StopKind.REST
            tags.optString("amenity") in setOf("cafe", "restaurant", "fast_food") -> StopKind.REST
            else -> return null
        }
        val (lat, lon) = when {
            e.has("lat") -> e.getDouble("lat") to e.getDouble("lon")
            e.has("center") -> e.getJSONObject("center").let { it.getDouble("lat") to it.getDouble("lon") }
            else -> return null
        }
        val name = listOf("name:ar", "name", "brand:ar", "brand", "operator").firstNotNullOfOrNull { k ->
            tags.optString(k).trim().takeIf { it.isNotEmpty() }
        }
        val limit = tags.optString("maxspeed").trim().toIntOrNull()?.takeIf { it in 20..200 }
        return Poi(kind, name, GeoPoint(lat, lon), limit)
    }

    /**
     * Places [pois] on [route]: keeps those within their kind's radius of the road, merges duplicates
     * (a station mapped as both a node and an area) and sorts them by distance along the route.
     */
    fun onRoute(route: Route, pois: List<Poi>): List<RouteStop> {
        val placed = pois.mapNotNull { p ->
            val pos = RouteMath.project(route, p.point)
            val radius = when (p.kind) {
                StopKind.FUEL -> FUEL_RADIUS_M
                StopKind.REST -> REST_RADIUS_M
                StopKind.CAMERA -> CAMERA_RADIUS_M * 3
            }
            if (pos.offsetM > radius) null
            else RouteStop(p.kind, p.name, p.point, RouteMath.roadM(route, pos.alongM), pos.offsetM, p.limitKmh)
        }.sortedBy { it.alongM }
        val out = ArrayList<RouteStop>()
        for (s in placed) {
            val i = out.indexOfFirst { it.kind == s.kind && abs(it.alongM - s.alongM) < DUPLICATE_M }
            when {
                i < 0 -> out += s
                nameScore(s.name) > nameScore(out[i].name) -> out[i] = s
            }
        }
        return out
    }

    private const val DUPLICATE_M = 150.0

    /** Of two copies of one place, keep the better name: Arabic first, then any name. */
    private fun nameScore(name: String?): Int = when {
        name == null -> 0
        name.any { it in '\u0600'..'\u06FF' } -> 2
        else -> 1
    }
}

/**
 * Open-Meteo hourly forecast for several places at once (no key): temperature, weather code,
 * visibility (fog) and rain chance. Times are unix seconds.
 */
object RoadWeatherClient {
    fun request(points: List<GeoPoint>): HttpRequest {
        require(points.isNotEmpty())
        val lat = points.joinToString(",") { "%.4f".format(Locale.US, it.lat) }
        val lon = points.joinToString(",") { "%.4f".format(Locale.US, it.lon) }
        return HttpRequest(
            "https://api.open-meteo.com/v1/forecast?latitude=$lat&longitude=$lon" +
                "&hourly=temperature_2m,weather_code,visibility,precipitation_probability" +
                "&forecast_days=3&timezone=GMT&timeformat=unixtime",
        )
    }

    /** One forecast per requested place, in request order. Null when the body is not an Open-Meteo answer. */
    fun parse(body: String): List<Hourly>? = runCatching {
        val trimmed = body.trimStart()
        val objects = if (trimmed.startsWith("[")) JSONArray(trimmed).let { a -> (0 until a.length()).map { a.getJSONObject(it) } }
        else listOf(JSONObject(trimmed))
        objects.map { hourlyOf(it.getJSONObject("hourly")) }
    }.getOrNull()

    /** One place's hourly series. Arrays are the same length; missing values are null. */
    class Hourly(
        val timeS: LongArray,
        val tempC: List<Double?>,
        val code: List<Int?>,
        val visibilityM: List<Double?>,
        val rainChance: List<Int?>,
    ) {
        /** Index of the hour nearest [epochMs], or -1 when the series is empty or [epochMs] is more than 2 h outside it. */
        fun nearest(epochMs: Long): Int {
            if (timeS.isEmpty()) return -1
            val s = epochMs / 1000
            var best = 0
            for (i in timeS.indices) if (abs(timeS[i] - s) < abs(timeS[best] - s)) best = i
            return if (abs(timeS[best] - s) <= 2 * 3600) best else -1
        }
    }

    private fun hourlyOf(h: JSONObject): Hourly {
        val t = h.getJSONArray("time")
        fun doubles(key: String): List<Double?> = h.optJSONArray(key).let { a ->
            List(t.length()) { i -> if (a == null || a.isNull(i)) null else a.optDouble(i).takeUnless { it.isNaN() } }
        }
        return Hourly(
            LongArray(t.length()) { t.getLong(it) },
            doubles("temperature_2m"),
            doubles("weather_code").map { it?.roundToInt() },
            doubles("visibility"),
            doubles("precipitation_probability").map { it?.roundToInt() },
        )
    }

    /** Visibility under this is fog ("شبورة") whatever the weather code says. */
    const val FOG_VISIBILITY_M = 1_000.0

    /** WMO weather code (+ visibility) to the sky shown on the card. */
    fun skyOf(code: Int, visibilityM: Double?): RoadSky = when {
        code in 95..99 -> RoadSky.STORM
        code in 51..67 || code in 80..82 -> RoadSky.RAIN
        code == 45 || code == 48 || (visibilityM != null && visibilityM < FOG_VISIBILITY_M) -> RoadSky.FOG
        code == 0 -> RoadSky.CLEAR
        code in 1..2 -> RoadSky.PARTLY
        else -> RoadSky.CLOUDY
    }

    /** True when the driver should slow down or wait: fog, rain or storm. */
    fun isWarning(sky: RoadSky): Boolean = sky == RoadSky.FOG || sky == RoadSky.RAIN || sky == RoadSky.STORM
}
