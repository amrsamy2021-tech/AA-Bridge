package dev.caraalink.hub.road

import dev.caraalink.hub.core.FatigueAlert
import dev.caraalink.hub.core.FatigueReason

/** What the road alerts say, in Egyptian Arabic. Pure, so the wording is tested and the same everywhere. */
object RoadPhrases {
    fun camera(stage: HazardAnnouncer.Stage, distanceM: Int, limitKmh: Int?): String {
        val head = when (stage) {
            HazardAnnouncer.Stage.FAR -> "رادار بعد ${roundM(distanceM)} متر"
            HazardAnnouncer.Stage.NEAR -> "رادار قريب"
        }
        return if (limitKmh != null) "$head، السرعة $limitKmh" else head
    }

    fun bump(distanceM: Int) = "مطب بعد ${roundM(distanceM)} متر"

    const val CAMERA_SAVED = "اتحفظ الرادار"

    fun fatigue(a: FatigueAlert): String = when (a.reason) {
        FatigueReason.LONG_DRIVE -> "بقالك ${a.drivingMinutes / 60} ساعة سايق، خد استراحة"
        FatigueReason.NIGHT_DRIVE -> "الوقت متأخر، خد استراحة قصيرة"
    }

    /** 487 → 500, 212 → 200: what a driver can take in. */
    fun roundM(m: Int): Int = if (m >= 100) ((m + 25) / 50) * 50 else ((m + 5) / 10) * 10
}
