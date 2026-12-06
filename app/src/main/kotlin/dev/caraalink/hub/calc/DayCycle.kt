package dev.caraalink.hub.calc

import dev.caraalink.hub.core.HubSettings.ThemeMode
import dev.caraalink.hub.core.PrayerDay
import dev.caraalink.hub.core.PrayerName
import java.time.ZonedDateTime

/**
 * Day, night and Ramadan from the prayer times the Hub already has (FEATURES-v3 F1). Pure, no Android.
 * Day runs from sunrise to Maghrib; without prayer times it falls back to 06:00-18:00.
 */
object DayCycle {

    enum class Phase { DAY, NIGHT }

    /** What the Ramadan pill says: the minutes to iftar before Maghrib, or suhoor until Fajr after it. */
    sealed interface RamadanCue {
        val day: Int
        data class Iftar(override val day: Int, val at: ZonedDateTime) : RamadanCue
        data class Suhoor(override val day: Int, val fajr: ZonedDateTime?) : RamadanCue
    }

    private const val FALLBACK_SUNRISE_HOUR = 6
    private const val FALLBACK_SUNSET_HOUR = 18
    private const val RAMADAN_MONTH = 9

    fun phase(now: ZonedDateTime, day: PrayerDay?, mode: ThemeMode = ThemeMode.AUTO): Phase = when (mode) {
        ThemeMode.DAY -> Phase.DAY
        ThemeMode.NIGHT -> Phase.NIGHT
        ThemeMode.AUTO -> {
            val sunrise = day?.at(PrayerName.SUNRISE)
            val maghrib = day?.at(PrayerName.MAGHRIB)
            val isDay = if (sunrise != null && maghrib != null) {
                !now.isBefore(sunrise) && now.isBefore(maghrib)
            } else {
                now.hour in FALLBACK_SUNRISE_HOUR until FALLBACK_SUNSET_HOUR
            }
            if (isDay) Phase.DAY else Phase.NIGHT
        }
    }

    /**
     * The Ramadan day number (1..30) for [now], or null outside Ramadan. The Hijri day starts at Maghrib,
     * so the evening before 1 Ramadan already counts (taraweeh, suhoor).
     */
    fun ramadanDay(now: ZonedDateTime, day: PrayerDay?, hijriOffsetDays: Int = 0): Int? {
        val maghrib = day?.at(PrayerName.MAGHRIB)
        val civil = if (maghrib != null && !now.isBefore(maghrib)) now.toLocalDate().plusDays(1) else now.toLocalDate()
        val h = Hijri.of(civil, hijriOffsetDays)
        return h.day.takeIf { h.month == RAMADAN_MONTH }
    }

    /** Iftar countdown from Fajr to Maghrib, suhoor otherwise; null outside Ramadan. */
    fun ramadanCue(now: ZonedDateTime, day: PrayerDay?, hijriOffsetDays: Int = 0): RamadanCue? {
        val n = ramadanDay(now, day, hijriOffsetDays) ?: return null
        val fajr = day?.at(PrayerName.FAJR)
        val maghrib = day?.at(PrayerName.MAGHRIB)
        return if (fajr != null && maghrib != null && !now.isBefore(fajr) && now.isBefore(maghrib)) {
            RamadanCue.Iftar(n, maghrib)
        } else {
            // After Maghrib the next Fajr is tomorrow's; today's list only has today's, so roll it a day.
            val nextFajr = fajr?.let { if (now.isBefore(it)) it else it.plusDays(1) }
            RamadanCue.Suhoor(n, nextFajr)
        }
    }

    private fun PrayerDay.at(name: PrayerName): ZonedDateTime? = times.firstOrNull { it.name == name }?.at
}
