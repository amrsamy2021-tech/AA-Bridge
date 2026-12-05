package dev.caraalink.hub.ui.prayer

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringArrayResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.sp
import dev.caraalink.R
import dev.caraalink.hub.calc.Qibla
import dev.caraalink.hub.core.PrayerName
import dev.caraalink.hub.ui.theme.Hub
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

/**
 * Compass dial with N on top and a needle pointing [bearingDeg] (degrees from true north). The car screen
 * has no heading sensor of its own, so this is the bearing to hold with north ahead, as in the prototype.
 */
@Composable
fun QiblaCompass(bearingDeg: Double, size: Dp, modifier: Modifier = Modifier) {
    val c = Hub.colors
    Box(modifier.size(size).testTag("qibla_compass"), contentAlignment = Alignment.TopCenter) {
        Canvas(Modifier.fillMaxSize()) {
            val r = this.size.minDimension / 2
            drawCircle(Brush.radialGradient(listOf(c.accent2.copy(alpha = 0.10f), c.card), center, r), r)
            drawCircle(c.cardBorder.copy(alpha = 0.5f), r - 1.5f, style = Stroke(3f))
            for (i in 0 until 8) rotate(i * 45f) {
                drawLine(c.muted.copy(alpha = 0.6f), Offset(center.x, center.y - r + 6f), Offset(center.x, center.y - r + if (i % 2 == 0) 18f else 12f), 3f)
            }
            rotate(bearingDeg.toFloat()) {
                drawLine(c.warn, center, Offset(center.x, center.y - r * 0.72f), strokeWidth = r * 0.09f, cap = StrokeCap.Round)
                drawCircle(c.warn, r * 0.07f, center)
            }
        }
        Text("N", fontSize = (size.value * 0.11f).sp, fontWeight = FontWeight.Bold, color = c.muted,
            modifier = Modifier.testTag("qibla_n"))
    }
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


/**
 * Text without the Cairo font's tall extra padding: big numbers (clocks, stats) then take only their own
 * height, so the layouts fit 1280x720 and 1024x600.
 */
fun androidx.compose.ui.text.TextStyle.tight(): androidx.compose.ui.text.TextStyle = copy(
    platformStyle = androidx.compose.ui.text.PlatformTextStyle(includeFontPadding = false),
    lineHeightStyle = androidx.compose.ui.text.style.LineHeightStyle(
        androidx.compose.ui.text.style.LineHeightStyle.Alignment.Center,
        androidx.compose.ui.text.style.LineHeightStyle.Trim.Both,
    ),
)
