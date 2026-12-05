package dev.caraalink.hub.store

import dev.caraalink.hub.core.FuelFill
import dev.caraalink.hub.core.MaintItem
import dev.caraalink.hub.core.Trip
import kotlin.math.floor

/** How far a maintenance item is from due (U-ST-2). Screens colour it by [Level]. */
object MaintMath {
    enum class Level { OK, WARN, DUE }

    data class Status(val kmLeft: Float?, val daysLeft: Int?, val level: Level)

    private const val DAY_MS = 86_400_000L

    /**
     * @param nowKm current odometer estimate, or null when unknown (only the date rule then applies)
     * @param warnKm warn when fewer kilometres than this are left
     * @param warnDays warn when fewer days than this are left
     */
    fun status(item: MaintItem, nowKm: Float?, nowMs: Long, warnKm: Float = 1_000f, warnDays: Int = 14): Status {
        val kmLeft = if (item.everyKm != null && item.lastKm != null && nowKm != null) {
            item.lastKm + item.everyKm - nowKm
        } else {
            null
        }
        val daysLeft = if (item.everyDays != null && item.lastAtMs != null) {
            floor((item.lastAtMs + item.everyDays * DAY_MS - nowMs).toDouble() / DAY_MS).toInt()
        } else {
            null
        }
        val level = when {
            (kmLeft != null && kmLeft <= 0f) || (daysLeft != null && daysLeft < 0) -> Level.DUE
            (kmLeft != null && kmLeft < warnKm) || (daysLeft != null && daysLeft < warnDays) -> Level.WARN
            else -> Level.OK
        }
        return Status(kmLeft, daysLeft, level)
    }

    /**
     * Odometer estimate: the latest fill that has a reading, plus the trips driven after it.
     * Null when no fill has a reading yet.
     */
    fun odometerKm(
        fills: List<FuelFill>,
        trips: List<Trip>,
    ): Float? {
        val anchor = fills.filter { it.odometerKm != null }.maxByOrNull { it.atMs } ?: return null
        return anchor.odometerKm!! + trips.filter { it.startMs >= anchor.atMs }.sumOf { it.km.toDouble() }.toFloat()
    }
}
