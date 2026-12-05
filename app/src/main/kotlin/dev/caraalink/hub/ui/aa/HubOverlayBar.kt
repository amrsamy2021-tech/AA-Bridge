package dev.caraalink.hub.ui.aa

import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.caraalink.R
import dev.caraalink.hub.core.HubServices
import dev.caraalink.hub.core.NavStep
import dev.caraalink.hub.core.PrayerDay
import dev.caraalink.hub.core.PrayerTime
import dev.caraalink.hub.ui.LocalHubSettings
import dev.caraalink.hub.ui.rememberHubNow
import dev.caraalink.hub.ui.theme.Hub
import dev.caraalink.hub.ui.theme.HubDimens
import dev.caraalink.hub.ui.theme.hubClickable
import dev.caraalink.hub.ui.theme.localDigits
import java.time.Duration
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import java.util.Locale

/** The floating bar over Android Auto (full_bar layout), fed from [HubServices]. */
@Composable
fun HubOverlayBar(onHome: () -> Unit, modifier: Modifier = Modifier) {
    val drive by HubServices.drive.state.collectAsState()
    val next by HubServices.prayer.next.collectAsState()
    val today by HubServices.prayer.today.collectAsState()
    val step by HubServices.nav.step.collectAsState()
    HubOverlayBarContent(
        speedKmh = drive.speedKmh, limitKmh = LocalHubSettings.current.speedLimitKmh, now = rememberHubNow(),
        today = today, next = next, step = step, onHome = onHome, modifier = modifier,
    )
}

/**
 * Speed ring · clock and date · next prayer with countdown · next turn · Home, in a smoked-glass capsule at the
 * top centre. The capsule takes every touch on it (AA under it never gets half a tap); anything outside it goes
 * to Android Auto.
 */
@Composable
fun HubOverlayBarContent(
    speedKmh: Float,
    limitKmh: Int,
    now: ZonedDateTime,
    today: PrayerDay?,
    next: PrayerTime?,
    step: NavStep?,
    onHome: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val c = Hub.colors
    val locale = LocalConfiguration.current.locales[0] ?: Locale.getDefault()
    val shape = RoundedCornerShape(AaLayouts.BAR_HEIGHT_DP.dp / 2)
    val over = speedKmh > limitKmh
    Row(
        modifier.height(AaLayouts.BAR_HEIGHT_DP.dp)
            .glass(shape, glow = if (over) c.hot else c.accent2.copy(alpha = 0.6f), elevation = 22.dp)
            .pointerInput(Unit) { detectTapGestures { } }
            .padding(start = 10.dp, end = 8.dp)
            .testTag("aa_overlay_bar"),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Box(Modifier.testTag("aa_bar_speed")) { SpeedRing(speedKmh, limitKmh, 66.dp) }
        Column {
            Text(
                localDigits(now.format(DateTimeFormatter.ofPattern("h:mm", Locale.US))),
                style = Hub.type.heading.copy(fontSize = 30.sp, fontWeight = FontWeight.ExtraBold, lineHeight = 30.sp),
                color = c.textStrong,
            )
            Text(
                localDigits(now.format(DateTimeFormatter.ofPattern("EEEE", locale)) + (today?.let { " · " + hijriNoYear(it.hijri) } ?: "")),
                style = Hub.type.caption.copy(fontSize = 13.sp, lineHeight = 15.sp), color = c.muted, maxLines = 1,
            )
        }
        if (next != null) {
            Separator()
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                IconBadge(AaIcon.MOSQUE, c.accent2)
                Column {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(prayerLabel(next.name), style = Hub.type.label.copy(fontSize = 17.sp), color = c.text)
                        Text(localDigits(next.at.format(DateTimeFormatter.ofPattern("h:mm", Locale.US))),
                            style = Hub.type.label.copy(fontSize = 17.sp), color = c.accent2)
                    }
                    Text(countdown(now, next.at), style = Hub.type.caption.copy(fontSize = 13.sp, lineHeight = 15.sp), color = c.muted)
                }
            }
        }
        if (step != null) {
            Separator()
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.testTag("aa_bar_turn")) {
                IconBadge(turnIcon(step.instruction), Color.White, background = Brush.linearGradient(listOf(c.go, c.go.copy(alpha = 0.6f))))
                Column(Modifier.width(150.dp)) {
                    Text(localDigits(step.distance ?: ""), style = Hub.type.label.copy(fontSize = 17.sp), color = c.textStrong, maxLines = 1)
                    Text(step.street ?: step.instruction, style = Hub.type.caption.copy(fontSize = 13.sp, lineHeight = 15.sp),
                        color = c.muted, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
        }
        HomeButton(onHome, Modifier.height(HubDimens.MinTouch))
    }
}

@Composable
private fun Separator() {
    Box(Modifier.width(1.dp).height(38.dp).background(
        Brush.verticalGradient(listOf(Color.Transparent, Color.White.copy(alpha = 0.18f), Color.Transparent)),
    ))
}

@Composable
internal fun IconBadge(icon: AaIcon, tint: Color, background: Brush? = null) {
    Box(
        Modifier.size(42.dp).clip(CircleShape)
            .background(background ?: Brush.linearGradient(listOf(tint.copy(alpha = 0.26f), tint.copy(alpha = 0.10f)))),
        contentAlignment = Alignment.Center,
    ) { AaGlyph(icon, if (background == null) tint else Color.White, 24.dp) }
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

/** The Hub's Home button around Android Auto: theme gradient, soft glow, drawn house icon. */
@Composable
fun HomeButton(onClick: () -> Unit, modifier: Modifier = Modifier) {
    val c = Hub.colors
    val shape = RoundedCornerShape(40.dp)
    Box(
        modifier.shadow(14.dp, shape, ambientColor = c.aaTile, spotColor = c.aaTile)
            .clip(shape).background(Brush.linearGradient(listOf(c.aaTile, c.aaTile.copy(alpha = 0.82f))))
            .background(Brush.verticalGradient(listOf(Color.White.copy(alpha = 0.20f), Color.Transparent)))
            .hubClickable(onClick = onClick).testTag("aa_home")
            .padding(horizontal = 24.dp),
        contentAlignment = Alignment.Center,
    ) {
        Row(Modifier.fillMaxHeight(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            AaGlyph(AaIcon.HOME, Color.White, 26.dp)
            Text(stringResource(R.string.hub_aa_home), style = Hub.type.body.copy(fontWeight = FontWeight.ExtraBold), color = Color.White)
        }
    }
}
