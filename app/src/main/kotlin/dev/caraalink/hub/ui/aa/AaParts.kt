package dev.caraalink.hub.ui.aa

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.caraalink.R
import dev.caraalink.hub.core.PrayerName
import dev.caraalink.hub.ui.theme.Hub
import dev.caraalink.hub.ui.theme.HubGlass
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

/**
 * One tap between the bar and split layouts on the car (PLAN §8 row 25). Neutral glass like Home; the glyph
 * shows the layout it switches TO: a screen with a side panel (split) or a screen with a top strip (bar).
 * Android Auto restarts briefly, since its margins change.
 */
@Composable
internal fun LayoutSwitchButton(toSplit: Boolean, onClick: () -> Unit, size: androidx.compose.ui.unit.Dp) {
    val c = dev.caraalink.hub.ui.theme.Hub.colors
    val label = androidx.compose.ui.res.stringResource(
        if (toSplit) dev.caraalink.R.string.hub_aa_to_split else dev.caraalink.R.string.hub_aa_to_bar,
    )
    dev.caraalink.hub.ui.theme.HubGlass(
        androidx.compose.ui.Modifier.size(size).testTag("aa_switch_layout")
            .semantics { contentDescription = label },
        onClick = onClick, radius = size / 2, contentAlignment = androidx.compose.ui.Alignment.Center,
    ) {
        androidx.compose.foundation.Canvas(androidx.compose.ui.Modifier.size(size * 0.42f)) {
            val sw = 2.dp.toPx()
            val col = c.textStrong
            val r = androidx.compose.ui.geometry.CornerRadius(3.dp.toPx())
            drawRoundRect(col, cornerRadius = r, style = androidx.compose.ui.graphics.drawscope.Stroke(sw))
            if (toSplit) {
                // Side panel on the right, where the sidebar goes.
                val x = this.size.width * 0.66f
                drawLine(col, androidx.compose.ui.geometry.Offset(x, 0f), androidx.compose.ui.geometry.Offset(x, this.size.height), sw)
                drawRect(col.copy(alpha = 0.35f), androidx.compose.ui.geometry.Offset(x, 0f),
                    androidx.compose.ui.geometry.Size(this.size.width - x, this.size.height))
            } else {
                // A strip along the top, where the bar floats.
                val h = this.size.height * 0.3f
                drawRect(col.copy(alpha = 0.35f), androidx.compose.ui.geometry.Offset.Zero,
                    androidx.compose.ui.geometry.Size(this.size.width, h))
                drawLine(col, androidx.compose.ui.geometry.Offset(0f, h), androidx.compose.ui.geometry.Offset(this.size.width, h), sw)
            }
        }
    }
}

/** A small round glass button with a text glyph (bar flip ⇄, fold ‹ ›, split swap ⇄). */
@Composable
internal fun GlyphButton(glyph: String, label: Int, tag: String, size: Dp = 52.dp, onClick: () -> Unit) {
    val description = stringResource(label)
    HubGlass(
        Modifier.size(size).testTag(tag).semantics { contentDescription = description },
        onClick = onClick, radius = size / 2, contentAlignment = Alignment.Center,
    ) {
        Text(
            glyph,
            style = Hub.type.body.copy(fontSize = (size.value * 0.46f).sp, fontWeight = FontWeight.Bold),
            color = Hub.colors.textStrong,
        )
    }
}
