package dev.caraalink.hub.ui.prayer

import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.res.stringArrayResource
import androidx.compose.ui.res.stringResource
import dev.caraalink.R
import dev.caraalink.hub.calc.Qibla
import dev.caraalink.hub.core.PrayerName
import dev.caraalink.hub.ui.theme.localDigits
import java.time.Duration
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.roundToInt

// Prayer helpers shared by Home, Prayer and Waiting.

@Composable
fun prayerLabel(name: PrayerName): String = stringResource(
    when (name) {
        PrayerName.FAJR -> R.string.hub_prayer_fajr
        PrayerName.SUNRISE -> R.string.hub_prayer_sunrise
        PrayerName.DHUHR -> R.string.hub_prayer_dhuhr
        PrayerName.ASR -> R.string.hub_prayer_asr
        PrayerName.MAGHRIB -> R.string.hub_prayer_maghrib
        PrayerName.ISHA -> R.string.hub_prayer_isha
    },
)

/** "٥:٠٢ ص" / "5:02 AM". */
@Composable
fun prayerClock(t: ZonedDateTime): String {
    val hm = t.format(DateTimeFormatter.ofPattern("h:mm", Locale.US))
    val ampm = stringResource(if (t.hour < 12) R.string.hub_am else R.string.hub_pm)
    return localDigits("$hm $ampm")
}

/** Time left as "h:mm" (never negative). */
@Composable
fun countdown(now: ZonedDateTime, at: ZonedDateTime): String {
    val m = Duration.between(now, at).toMinutes().coerceAtLeast(0)
    return localDigits("%d:%02d".format(Locale.US, m / 60, m % 60))
}

/** "جنوب شرق" for a bearing. */
@Composable
fun compassPointLabel(deg: Double): String = stringArrayResource(R.array.hub_compass_points)[Qibla.compassPoint(deg)]

/** Time left in words under an hour ("٢٣ دقيقة"), else "h:mm". */
@Composable
fun countdownWords(now: ZonedDateTime, at: ZonedDateTime): String {
    val m = Duration.between(now, at).toMinutes().coerceAtLeast(0)
    return if (m < 60) stringResource(R.string.hub_minutes, localDigits(m.toString())) else countdown(now, at)
}

/** "١٣٦° جنوب شرق". */
@Composable
fun qiblaLine(deg: Double): String = localDigits("${deg.roundToInt()}°") + " " + compassPointLabel(deg)

/** Distance to Makkah, rounded to 10 km: "مكة · ١٬٢٩٠ كم". */
@Composable
fun makkahLine(lat: Double, lon: Double): String {
    val km = (Qibla.distanceKm(lat, lon) / 10).roundToInt() * 10
    return stringResource(R.string.hub_makkah_km, localDigits("%,d".format(Locale.US, km)))
}


