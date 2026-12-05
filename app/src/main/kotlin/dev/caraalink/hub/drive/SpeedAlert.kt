package dev.caraalink.hub.drive

/**
 * Over-limit state and a one-shot alert (U-DR-5). [over] follows the speed exactly (red edge on screen);
 * the alert fires once per excursion and re-arms only after dropping [rearmBelowKmh] under the limit.
 */
class SpeedAlert(private val rearmBelowKmh: Float = 5f) {
    var over = false
        private set
    private var armed = true

    /** Returns true when an alert should sound now. */
    fun update(speedKmh: Float, limitKmh: Int, hasFix: Boolean = true): Boolean {
        if (!hasFix) {
            over = false
            return false
        }
        over = speedKmh > limitKmh
        if (speedKmh <= limitKmh - rearmBelowKmh) armed = true
        if (over && armed) {
            armed = false
            return true
        }
        return false
    }

    fun reset() {
        over = false
        armed = true
    }
}
