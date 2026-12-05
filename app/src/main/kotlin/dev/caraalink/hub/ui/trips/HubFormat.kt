package dev.caraalink.hub.ui.trips

import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.stringResource
import dev.caraalink.R
import dev.caraalink.hub.ui.theme.localDigits
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle
import java.util.Locale
import kotlin.math.roundToInt

// Number and date wording shared by the WS4 car screens (trips, fuel, maintenance, speedometer, parked).

/** "47.3" or "240" (one decimal under 100, none above), in the screen's digits. */
@Composable
fun km(value: Float): String = localDigits(kmPlain(value))

fun kmPlain(value: Float): String =
    if (value < 100f) String.format(Locale.US, "%.1f", value) else value.roundToInt().toString()

/** Whole number in the screen's digits. */
@Composable
fun whole(value: Float): String = localDigits(value.roundToInt().toString())

/** "58 min" or "2 h 55 min". */
@Composable
fun duration(minutes: Long): String = if (minutes < 60) {
    stringResource(R.string.hub_min_value, localDigits(minutes.toString()))
} else {
    stringResource(R.string.hub_trip_hours, localDigits((minutes / 60).toString()), localDigits((minutes % 60).toString()))
}

/** "Today 8:10", "Yesterday", the weekday within a week, else the date. */
@Composable
fun dayLabel(atMs: Long, today: LocalDate, zone: ZoneId, withTime: Boolean = false): String {
    val locale = LocalConfiguration.current.locales[0] ?: Locale.getDefault()
    val at = Instant.ofEpochMilli(atMs).atZone(zone)
    val date = at.toLocalDate()
    val day = when {
        date == today -> stringResource(R.string.hub_today)
        date == today.minusDays(1) -> stringResource(R.string.hub_yesterday)
        date.isAfter(today.minusDays(7)) -> date.dayOfWeek.getDisplayName(TextStyle.FULL, locale)
        else -> date.format(DateTimeFormatter.ofPattern("d MMM", locale))
    }
    if (!withTime) return localDigits(day)
    return localDigits("$day • " + at.format(DateTimeFormatter.ofPattern("h:mm a", locale)))
}

/** Whole number with thousands grouping: "1,630" / "١٬٦٣٠". */
@Composable
fun grouped(value: Float): String =
    localDigits(String.format(Locale.US, "%,d", value.roundToInt())).let { s -> if (s.any { it in '٠'..'٩' }) s.replace(',', '٬') else s }
