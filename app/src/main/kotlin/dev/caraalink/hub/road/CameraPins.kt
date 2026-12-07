package dev.caraalink.hub.road

import dev.caraalink.hub.core.Hazard
import dev.caraalink.hub.core.HazardKind

/**
 * Pin taps that should not become a new camera (car test 4: with the screen lagging, Amr tapped the pin several
 * times and each tap saved another camera on the same spot). Pure, for JVM tests.
 */
object CameraPins {
    /** Closer than this to a known camera watching the same way = the same camera. */
    const val SAME_SPOT_M = 50.0
    private const val SAME_WAY_DEG = 45f

    /** The camera this pin repeats, if any: within [SAME_SPOT_M] and facing the same way (or either way unknown). */
    fun existing(lat: Double, lon: Double, bearingDeg: Float?, nearby: List<Hazard>): Hazard? = nearby.asSequence()
        .filter { it.kind == HazardKind.CAMERA }
        .filter { it.bearingDeg == null || bearingDeg == null || RoadGeo.angleDiff(it.bearingDeg!!, bearingDeg) <= SAME_WAY_DEG }
        .map { it to RoadGeo.distanceM(lat, lon, it.lat, it.lon) }
        .filter { it.second <= SAME_SPOT_M }
        .minByOrNull { it.second }
        ?.first
}
