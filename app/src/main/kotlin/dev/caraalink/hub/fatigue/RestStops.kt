package dev.caraalink.hub.fatigue

import dev.caraalink.hub.core.RestStop
import dev.caraalink.hub.core.RestStopKind
import dev.caraalink.hub.road.RoadGeo
import dev.caraalink.hub.road.RoadIndex
import kotlin.math.roundToInt

/** The place the rest alert suggests: the nearest rest area, café or fuel station ahead of the car, offline. */
object RestStops {
    const val SEARCH_M = 25_000.0

    /** A rest area counts as nearer than a café, and a café nearer than a petrol station, at the same distance. */
    private val PREFERENCE = mapOf(RestStopKind.REST_AREA to 0.7, RestStopKind.CAFE to 0.85, RestStopKind.FUEL to 1.0)

    fun pick(index: RoadIndex, lat: Double, lon: Double, bearingDeg: Float?): RestStop? =
        index.restStopsNear(lat, lon, SEARCH_M)
            .filter { (p, d) -> bearingDeg == null || d < 300 || RoadGeo.angleDiff(bearingDeg, RoadGeo.bearingDeg(lat, lon, p.lat, p.lon)) <= 60f }
            .minByOrNull { (p, d) -> d * (PREFERENCE[p.kind] ?: 1.0) }
            ?.let { (p, d) -> RestStop(p.name, p.kind, p.lat, p.lon, d.roundToInt()) }
}
