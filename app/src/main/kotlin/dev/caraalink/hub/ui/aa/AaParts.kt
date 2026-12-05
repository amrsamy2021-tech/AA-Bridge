package dev.caraalink.hub.ui.aa

import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import dev.caraalink.R
import dev.caraalink.hub.core.PrayerName
import dev.caraalink.hub.ui.theme.HubIcon
import dev.caraalink.hub.ui.theme.HubIcons
import dev.caraalink.hub.ui.theme.localDigits
import java.time.Duration
import java.time.ZonedDateTime

/** Which way the next turn goes, from Maps' instruction text (when Maps sent no picture). */
enum class TurnDir { RIGHT, LEFT, U_TURN, STRAIGHT }

internal fun turnDir(instruction: String): TurnDir {
    val i = instruction.lowercase()
    return when {
        "u-turn" in i || "دوران" in i || "ارجع" in i -> TurnDir.U_TURN
        "left" in i || "يسار" in i -> TurnDir.LEFT
        "right" in i || "يمين" in i -> TurnDir.RIGHT
        else -> TurnDir.STRAIGHT
    }
}

/** A text arrow for the turn (logs and plain-text places). */
internal fun turnArrow(instruction: String): String = when (turnDir(instruction)) {
    TurnDir.U_TURN -> "↶"
    TurnDir.LEFT -> "↰"
    TurnDir.RIGHT -> "↱"
    TurnDir.STRAIGHT -> "↑"
}

/**
 * The turn as a line icon that points the real way in both languages: the shared Turn icon mirrors itself
 * in Arabic, which is right for "forward" arrows but wrong for a left or right turn.
 */
@Composable
internal fun TurnIcon(instruction: String, tint: Color, size: Dp, modifier: Modifier = Modifier) {
    val dir = turnDir(instruction)
    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
        Box(modifier.graphicsLayer {
            if (dir == TurnDir.LEFT) scaleX = -1f
            if (dir == TurnDir.STRAIGHT) rotationZ = -90f
            if (dir == TurnDir.U_TURN) rotationZ = 180f
        }) { HubIcon(HubIcons.Turn, tint = tint, size = size) }
    }
}

/** "25 جمادى الآخرة 1448" without the year. */
internal fun hijriNoYear(hijri: String): String = hijri.replace(Regex("\\s*\\p{Nd}{4}\\s*$"), "").trim()

/** "in 23 min" / "بعد ٢٣ د" until [at]. */
@Composable
internal fun countdown(now: ZonedDateTime, at: ZonedDateTime): String {
    val mins = Duration.between(now, at).toMinutes().coerceAtLeast(0)
    return localDigits(
        if (mins < 60) stringResource(R.string.hub_aa_in_min, mins.toString())
        else stringResource(R.string.hub_aa_in_h_min, (mins / 60).toString(), (mins % 60).toString()),
    )
}

@Composable
internal fun prayerLabel(name: PrayerName): String = stringResource(
    when (name) {
        PrayerName.FAJR -> R.string.hub_prayer_fajr
        PrayerName.SUNRISE -> R.string.hub_prayer_sunrise
        PrayerName.DHUHR -> R.string.hub_prayer_dhuhr
        PrayerName.ASR -> R.string.hub_prayer_asr
        PrayerName.MAGHRIB -> R.string.hub_prayer_maghrib
        PrayerName.ISHA -> R.string.hub_prayer_isha
    },
)
