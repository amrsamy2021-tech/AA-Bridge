package dev.caraalink.hub.ui.maint

import dev.caraalink.hub.core.MaintItem

/** How due a maintenance item is. [used] runs 0..1 (past 1 when overdue). */
data class MaintStatus(val used: Float, val kmLeft: Int?, val daysLeft: Int?, val level: Level) {
    enum class Level { OK, WARN, DUE, UNKNOWN }

    companion object {
        private const val DAY_MS = 86_400_000L
        const val WARN_KM = 1_000
        const val WARN_DAYS = 30
        const val WARN_FRACTION = 0.2f

        /**
         * Status of [item] at odometer [odometerKm] and time [nowMs]. Items with both a km and a day interval
         * take whichever is closer. Warn under 1000 km, 30 days or 20 % of the interval left; due at zero.
         */
        fun of(item: MaintItem, odometerKm: Float?, nowMs: Long): MaintStatus {
            var used = -1f
            var kmLeft: Int? = null
            var daysLeft: Int? = null
            var warn = false
            if (item.everyKm != null && item.lastKm != null && odometerKm != null && item.everyKm > 0) {
                val left = item.lastKm + item.everyKm - odometerKm
                kmLeft = Math.round(left)
                used = maxOf(used, (odometerKm - item.lastKm) / item.everyKm)
                warn = warn || left < WARN_KM || left / item.everyKm < WARN_FRACTION
            }
            if (item.everyDays != null && item.lastAtMs != null && item.everyDays > 0) {
                val elapsed = ((nowMs - item.lastAtMs) / DAY_MS).toInt()
                val left = item.everyDays - elapsed
                daysLeft = left
                used = maxOf(used, elapsed.toFloat() / item.everyDays)
                warn = warn || left < WARN_DAYS || left.toFloat() / item.everyDays < WARN_FRACTION
            }
            if (kmLeft == null && daysLeft == null) return MaintStatus(0f, null, null, Level.UNKNOWN)
            val due = (kmLeft != null && kmLeft <= 0) || (daysLeft != null && daysLeft <= 0)
            val level = when { due -> Level.DUE; warn -> Level.WARN; else -> Level.OK }
            return MaintStatus(used.coerceAtLeast(0f), kmLeft, daysLeft, level)
        }
    }
}
