package dev.caraalink.hub.road

import dev.caraalink.hub.core.HazardAhead

/**
 * The whole road logic for one GPS fix, without Android: limit under the car, camera and bump ahead, and what
 * to say out loud. [LiveRoadSource] feeds it fixes and an up-to-date [RoadIndex].
 */
class RoadEngine(defaults: (RoadClass) -> Int = { it.defaultKmh }) {

    data class Settings(val camerasOn: Boolean = true, val warnM: Int = 500, val bumpsOn: Boolean = true)

    data class Result(
        val limit: Limit?,
        val camera: HazardAhead?,
        val bump: HazardAhead?,
        /** Say this camera now (500 m, then 200 m). */
        val sayCamera: HazardAnnouncer.Announcement? = null,
        /** Say this bump now (once, at [BUMP_WARN_M]). */
        val sayBump: HazardAnnouncer.Announcement? = null,
    )

    private val limits = LimitResolver(defaults)
    private val finder = HazardFinder()
    private val cameraVoice = HazardAnnouncer(nearM = CAMERA_NEAR_M)
    private val bumpVoice = HazardAnnouncer(nearM = 0)

    fun reset() {
        limits.reset()
        cameraVoice.reset()
        bumpVoice.reset()
    }

    fun onFix(lat: Double, lon: Double, bearingDeg: Float?, nowMs: Long, index: RoadIndex, s: Settings): Result {
        if (!s.camerasOn && !s.bumpsOn) return Result(null, null, null)
        val limit = if (s.camerasOn) limits.update(index.matchRoad(lat, lon, bearingDeg), nowMs) else null

        val camera = if (s.camerasOn) {
            val lookM = s.warnM * LOOK_AHEAD
            finder.nearestAhead(lat, lon, bearingDeg, index.camerasNear(lat, lon, lookM), lookM)
        } else null

        val bump = if (s.bumpsOn) {
            val confirmed = index.bumpsNear(lat, lon, BUMP_WARN_M * LOOK_AHEAD).filter(BumpLearner::isConfirmed)
            finder.nearestAhead(lat, lon, bearingDeg, confirmed, BUMP_WARN_M * LOOK_AHEAD)
        } else null

        return Result(
            limit = limit,
            // The card shows from the warning distance on; the look-ahead margin only keeps the announcer honest.
            camera = camera?.takeIf { it.distanceM <= s.warnM },
            bump = bump?.takeIf { it.distanceM <= BUMP_WARN_M },
            sayCamera = cameraVoice.update(camera, s.warnM, nowMs),
            sayBump = bumpVoice.update(bump, BUMP_WARN_M, nowMs),
        )
    }

    companion object {
        const val CAMERA_NEAR_M = 200
        const val BUMP_WARN_M = 150
        private const val LOOK_AHEAD = 1.3
    }
}
