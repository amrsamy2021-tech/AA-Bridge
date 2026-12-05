package dev.caraalink.hub.calc

import com.batoulapps.adhan.CalculationMethod
import com.batoulapps.adhan.Coordinates
import com.batoulapps.adhan.PrayerTimes
import com.batoulapps.adhan.data.DateComponents
import dev.caraalink.hub.core.PrayerDay
import dev.caraalink.hub.core.PrayerName
import dev.caraalink.hub.core.PrayerTime
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZonedDateTime
import java.util.Locale

/**
 * Prayer times with the Adhan library, Egyptian General Authority of Survey method (Fajr 19.5°, Isha 17.5°,
 * Shafi Asr). Pure JVM: no Android, so it runs in plain unit tests.
 */
object PrayerCalc {

    /** Prayers that have an adhan; sunrise is shown but never "next". */
    val FIVE = listOf(PrayerName.FAJR, PrayerName.DHUHR, PrayerName.ASR, PrayerName.MAGHRIB, PrayerName.ISHA)

    fun times(date: LocalDate, lat: Double, lon: Double, zone: ZoneId): List<PrayerTime> {
        val pt = PrayerTimes(
            Coordinates(lat, lon),
            DateComponents(date.year, date.monthValue, date.dayOfMonth),
            CalculationMethod.EGYPTIAN.parameters,
        )
        fun z(d: java.util.Date) = d.toInstant().atZone(zone)
        return listOf(
            PrayerTime(PrayerName.FAJR, z(pt.fajr)),
            PrayerTime(PrayerName.SUNRISE, z(pt.sunrise)),
            PrayerTime(PrayerName.DHUHR, z(pt.dhuhr)),
            PrayerTime(PrayerName.ASR, z(pt.asr)),
            PrayerTime(PrayerName.MAGHRIB, z(pt.maghrib)),
            PrayerTime(PrayerName.ISHA, z(pt.isha)),
        )
    }

    fun day(
        date: LocalDate, lat: Double, lon: Double, zone: ZoneId,
        hijriOffsetDays: Int = 0, locale: Locale = Locale("ar"),
    ): PrayerDay = PrayerDay(
        date = date,
        times = times(date, lat, lon, zone),
        qiblaDeg = Qibla.bearing(lat, lon),
        hijri = Hijri.format(date, hijriOffsetDays, locale),
    )

    /** The next of the five prayers strictly after [now]; after Isha it is tomorrow's Fajr (U-PR-3). */
    fun next(now: ZonedDateTime, lat: Double, lon: Double): PrayerTime {
        val zone = now.zone
        val today = times(now.toLocalDate(), lat, lon, zone).filter { it.name in FIVE }
        return today.firstOrNull { it.at.isAfter(now) }
            ?: times(now.toLocalDate().plusDays(1), lat, lon, zone).first { it.name == PrayerName.FAJR }
    }
}
