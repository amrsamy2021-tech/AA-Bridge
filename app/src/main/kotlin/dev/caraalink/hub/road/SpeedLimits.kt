package dev.caraalink.hub.road

import dev.caraalink.hub.core.LimitSource

/** The limit for the road under the car, from OSM `maxspeed` or, failing that, the default for the road type. */
data class Limit(val kmh: Int, val source: LimitSource)

/**
 * Turns road matches into a steady limit. GPS hops between a road and its service road or a crossing street,
 * so a new value must hold for [confirmFixes] fixes in a row before it shows, and a lost match (bridge, tunnel,
 * car park) keeps the last value for [holdMs] before it clears.
 *
 * @param defaults km/h per road type; the phone settings can change them (FEATURES-v3 F8 "default per road type").
 */
class LimitResolver(
    private val defaults: (RoadClass) -> Int = { it.defaultKmh },
    private val confirmFixes: Int = 2,
    private val holdMs: Long = 15_000,
) {
    var current: Limit? = null
        private set

    private var candidate: Limit? = null
    private var candidateRun = 0
    private var lastMatchMs: Long? = null

    fun reset() {
        current = null
        candidate = null
        candidateRun = 0
        lastMatchMs = null
    }

    /** Feed one fix's match (null = no road nearby). Returns the limit to show. */
    fun update(match: RoadIndex.Match?, nowMs: Long): Limit? {
        val seen = match?.let(::limitOf)
        if (seen == null) {
            val last = lastMatchMs
            if (last == null || nowMs - last > holdMs) current = null
            candidate = null
            candidateRun = 0
            return current
        }
        lastMatchMs = nowMs
        if (seen == current) {
            candidate = null
            candidateRun = 0
            return current
        }
        candidateRun = if (seen == candidate) candidateRun + 1 else 1
        candidate = seen
        // The very first value shows at once: nothing is on screen to flicker yet.
        if (current == null || candidateRun >= confirmFixes) {
            current = seen
            candidate = null
            candidateRun = 0
        }
        return current
    }

    fun limitOf(match: RoadIndex.Match): Limit =
        match.way.maxspeedKmh?.let { Limit(it, LimitSource.OSM) } ?: Limit(defaults(match.way.roadClass), LimitSource.DEFAULT)
}
