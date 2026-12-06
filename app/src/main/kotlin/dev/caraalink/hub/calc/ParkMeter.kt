package dev.caraalink.hub.calc

/**
 * The paid-parking meter (FEATURES-v3 F4). Pure state: when the paid time ends. Started from the car's
 * Parked screen or from the phone's "عربيتك هنا" notification, extended in steps, warned before it runs out.
 */
data class ParkMeter(val endsAtMs: Long? = null) {

    val running: Boolean get() = endsAtMs != null

    /** Adds [minutes]: from now when stopped or already expired, else on top of the time left. */
    fun add(minutes: Int, nowMs: Long): ParkMeter {
        val base = endsAtMs?.takeIf { it > nowMs } ?: nowMs
        return ParkMeter(base + minutes * 60_000L)
    }

    fun stop(): ParkMeter = ParkMeter(null)

    /** Whole and partial time left in ms, 0 once expired, null when stopped. */
    fun remainingMs(nowMs: Long): Long? = endsAtMs?.let { (it - nowMs).coerceAtLeast(0L) }

    fun expired(nowMs: Long): Boolean = endsAtMs != null && nowMs >= endsAtMs

    /** When to warn, [warnMin] before the end; null if that moment has passed or nothing runs. */
    fun warnAtMs(warnMin: Int, nowMs: Long): Long? =
        endsAtMs?.minus(warnMin * 60_000L)?.takeIf { warnMin > 0 && it > nowMs }

    companion object {
        /** The steps offered on the car and on the phone notification. */
        val STEPS_MIN = listOf(30, 60, 120)

        /** "1:12" for a [ms] left, rounded up to the minute so 0:00 shows only when it is over. */
        fun format(ms: Long): String {
            val min = (ms + 59_999) / 60_000
            return "${min / 60}:${(min % 60).toString().padStart(2, '0')}"
        }
    }
}
