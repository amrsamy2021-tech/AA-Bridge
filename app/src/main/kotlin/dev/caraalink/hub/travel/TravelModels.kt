package dev.caraalink.hub.travel

// Travel mode (FEATURES-v3 F14, WS9). Plain Kotlin: no Android types, so the whole planner runs in JVM tests.

/** A point on earth. */
data class GeoPoint(val lat: Double, val lon: Double)

/** A destination the user can pick. [name] is shown as is (Arabic for the bundled list). */
data class Place(val name: String, val point: GeoPoint)

/** Where the route geometry came from. */
enum class RouteKind {
    /** Road geometry from the OSRM router. */
    ROAD,
    /** No router answer: a straight line with a detour factor, so time and fuel are estimates. */
    STRAIGHT,
}

/**
 * A driving route: its points, the distance along it to each point ([cumulativeM]) and the router's
 * driving time. Built once per plan; everything else reads it.
 */
class Route(val points: List<GeoPoint>, val kind: RouteKind, val durationS: Double, lengthM: Double? = null) {
    init { require(points.size >= 2) { "a route needs two points" } }

    /** Distance from the start to each point, in metres, same size as [points]. */
    val cumulativeM: DoubleArray = RouteMath.cumulative(points)

    /** Road length in metres. A straight-line route is scaled up to its detour estimate. */
    val lengthM: Double = lengthM ?: cumulativeM.last()

    /** Geometry length is the line drawn; [lengthM] may be longer for [RouteKind.STRAIGHT]. */
    val geometryM: Double get() = cumulativeM.last()

    /** Average speed the router expects, m/s. */
    val speedMps: Double get() = if (durationS > 0) lengthM / durationS else TravelMath.DEFAULT_SPEED_MPS

    val start: GeoPoint get() = points.first()
    val end: GeoPoint get() = points.last()
}

/** What a stop along the route is. */
enum class StopKind { FUEL, REST, CAMERA }

/**
 * A point of interest near the route. [alongM] is the route distance from the start to the point
 * nearest the stop, [offsetM] how far off the road it is.
 */
data class RouteStop(
    val kind: StopKind,
    val name: String?,
    val point: GeoPoint,
    val alongM: Double,
    val offsetM: Double,
    /** Camera limit, when OSM or the user gave one. */
    val limitKmh: Int? = null,
)

/** A raw point of interest before it is placed on the route. */
data class Poi(val kind: StopKind, val name: String?, val point: GeoPoint, val limitKmh: Int? = null)

/** Sky along the road, from the forecast for the hour the car gets there. */
enum class RoadSky { CLEAR, PARTLY, CLOUDY, FOG, RAIN, STORM }

/** The forecast at one place on the route for the hour the car is expected there. */
data class RoadWeather(
    val alongM: Double,
    val point: GeoPoint,
    val label: String?,
    val etaMs: Long,
    val tempC: Int,
    val code: Int,
    val visibilityM: Double?,
    val rainChance: Int?,
) {
    val sky: RoadSky get() = RoadWeatherClient.skyOf(code, visibilityM)
}

/** The next stop worth telling the driver about, with what it means for them. */
data class StopAdvice(
    val stop: RouteStop,
    /** Road distance from the car, metres. */
    val distanceM: Double,
    /** Expected driving time to get there, minutes. */
    val minutes: Int,
    /** Tank level when arriving there, 0..100; null when the tank is unknown. */
    val tankPercentThere: Int? = null,
    /** True when the driver should stop here (fuel below the reserve before the next one, or rest due). */
    val due: Boolean = false,
)
