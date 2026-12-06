package dev.caraalink.hub.ui.aa

import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.caraalink.R
import dev.caraalink.hub.core.HubServices
import dev.caraalink.hub.core.PrayerTime
import dev.caraalink.hub.ui.LocalHubSettings
import dev.caraalink.hub.ui.rememberHubNow
import dev.caraalink.hub.ui.theme.Hub
import dev.caraalink.hub.ui.theme.HubGlass
import dev.caraalink.hub.ui.theme.HubGlyph
import dev.caraalink.hub.ui.theme.HubGlyphIcon
import dev.caraalink.hub.ui.theme.HubIcon
import dev.caraalink.hub.ui.theme.HubIcons
import dev.caraalink.hub.ui.theme.HubPrimaryButton
import dev.caraalink.hub.ui.theme.localDigits
import dev.caraalink.hub.ui.theme.numerals
import dev.caraalink.hub.ui.theme.softShadow
import dev.caraalink.hub.ui.theme.tightLine
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.roundToInt

/** The floating bar over Android Auto (full_bar layout), fed from [HubServices]. */
@Composable
fun HubOverlayBar(onHome: () -> Unit, modifier: Modifier = Modifier, onSwitchLayout: (() -> Unit)? = null) {
    val drive by HubServices.drive.state.collectAsState()
    val next by HubServices.prayer.next.collectAsState()
    HubOverlayBarContent(
        speedKmh = drive.speedKmh, limitKmh = LocalHubSettings.current.speedLimitKmh, now = rememberHubNow(),
        next = next, onHome = onHome, modifier = modifier, onSwitchLayout = onSwitchLayout,
    )
}

/**
 * Frosted pill (PLAN §9): speed and clock in light gradient numerals, next prayer, and Home as an AA-style
 * glossy tile. The pill takes every touch on it, so AA under it never gets half a tap; anything outside it
 * goes to Android Auto.
 */
@Composable
fun HubOverlayBarContent(
    speedKmh: Float,
    limitKmh: Int,
    now: ZonedDateTime,
    next: PrayerTime?,
    onHome: () -> Unit,
    modifier: Modifier = Modifier,
    onSwitchLayout: (() -> Unit)? = null,
) {
    val c = Hub.colors
    val over = speedKmh > limitKmh
    Row(
        modifier.height(AaLayouts.BAR_HEIGHT_DP.dp)
            .drawBehind { frostedPill(if (over) c.hot else null) }
            .pointerInput(Unit) { detectTapGestures { } }
            .padding(start = 26.dp, end = 8.dp)
            .testTag("aa_overlay_bar"),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(18.dp),
    ) {
        Row(verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(6.dp),
            modifier = Modifier.testTag("aa_bar_speed")) {
            Text(localDigits(speedKmh.roundToInt().toString()),
                style = Hub.type.number.copy(fontSize = 40.sp, lineHeight = 42.sp, fontWeight = FontWeight.Bold).numerals(hot = over),
                modifier = Modifier.tightLine(44.dp))
            Text(stringResource(R.string.hub_aa_kmh), style = Hub.type.label.copy(fontSize = 14.sp),
                color = c.label, modifier = Modifier.padding(bottom = 4.dp))
        }
        Divider()
        Text(
            // Same digit system as the rest of the Hub (Arabic-Indic unless the phone picks Latin).
            localDigits(now.format(DateTimeFormatter.ofPattern("h:mm", Locale.US))),
            style = Hub.type.number.copy(fontSize = 30.sp, lineHeight = 32.sp, fontWeight = FontWeight.SemiBold),
            color = c.textStrong,
            modifier = Modifier.tightLine(30.dp).testTag("aa_bar_clock"),
        )
        if (next != null) {
            Divider()
            // Prayer chip: name + time in one run, e.g. "المغرب ٤:٥٧".
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.testTag("aa_bar_prayer")) {
                HubGlyphIcon(HubGlyph.PRAYER, size = 28.dp, tint = c.accent2) // clay icon (PLAN §8 rows 15-16)
                Text(prayerLabel(next.name) + " " + localDigits(next.at.format(DateTimeFormatter.ofPattern("h:mm", Locale.US))),
                    style = Hub.type.label.copy(fontSize = 17.sp, fontWeight = FontWeight.SemiBold), color = c.text, maxLines = 1)
            }
        }
        // Neutral glass, no accent glow: speed stays the loudest thing on the bar.
        HomeButton(onHome, Modifier.heightIn(min = 58.dp).height(60.dp), radius = 30.dp, neutral = true)
        onSwitchLayout?.let { LayoutSwitchButton(toSplit = true, onClick = it, size = 60.dp) }
    }
}

/** rgba(8,12,18,.62) pill, white 8% ring, 16% top highlight, deep shadow (red glow over the limit). */
private fun androidx.compose.ui.graphics.drawscope.DrawScope.frostedPill(glow: Color?) {
    val r = size.height / 2
    softShadow(Color.Black.copy(alpha = 0.7f), r, blur = 24.dp.toPx(), offsetY = 12.dp.toPx(), spread = -8.dp.toPx())
    if (glow != null) softShadow(glow.copy(alpha = 0.5f), r, blur = 18.dp.toPx(), spread = 2.dp.toPx())
    drawRoundRect(Color(0xFF080C12).copy(alpha = 0.78f), cornerRadius = CornerRadius(r))
    drawRoundRect(Brush.verticalGradient(0f to Color.White.copy(alpha = 0.07f), 0.6f to Color.White.copy(alpha = 0.015f)),
        cornerRadius = CornerRadius(r))
    val sw = 1.dp.toPx()
    drawRoundRect(Color.White.copy(alpha = 0.08f), Offset(sw / 2, sw / 2), Size(size.width - sw, size.height - sw),
        CornerRadius(r - sw / 2), style = Stroke(sw))
    drawLine(Brush.horizontalGradient(listOf(Color.Transparent, Color.White.copy(alpha = 0.16f), Color.Transparent)),
        Offset(r, sw * 1.5f), Offset(size.width - r, sw * 1.5f), sw)
}

@Composable
private fun Divider() {
    Box(Modifier.width(1.dp).height(30.dp).background(
        Brush.verticalGradient(listOf(Color.Transparent, Color.White.copy(alpha = 0.16f), Color.Transparent)),
    ))
}

/** Home around Android Auto: the theme's glossy AA tile with a house icon. */
@Composable
fun HomeButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    radius: androidx.compose.ui.unit.Dp = 26.dp,
    neutral: Boolean = false,
) {
    if (neutral) {
        HubGlass(modifier.testTag("aa_home"), onClick = onClick, radius = radius, contentAlignment = Alignment.Center) {
            Row(Modifier.padding(horizontal = 24.dp), verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                HubIcon(HubIcons.Home, tint = Hub.colors.textStrong, size = 22.dp)
                Text(stringResource(R.string.hub_aa_home), style = Hub.type.body.copy(fontWeight = FontWeight.Bold, fontSize = 19.sp),
                    color = Hub.colors.textStrong)
            }
        }
        return
    }
    HubPrimaryButton(onClick, Hub.colors.aaTile, modifier.testTag("aa_home"), radius = radius) {
        HubIcon(HubIcons.Home, tint = Color.White, size = 24.dp)
        Text(stringResource(R.string.hub_aa_home), style = Hub.type.body.copy(fontWeight = FontWeight.Bold, fontSize = 20.sp),
            color = Color.White)
    }
}
