package dev.caraalink.hub.ui.aa

import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.awaitTouchSlopOrCancellation
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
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
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.caraalink.R
import dev.caraalink.hub.core.HubServices
import dev.caraalink.hub.core.PrayerTime
import dev.caraalink.hub.ui.LocalHubSettings
import dev.caraalink.hub.ui.eq.EqButton
import dev.caraalink.hub.ui.road.LimitSign
import dev.caraalink.hub.ui.road.RadarPinButton
import dev.caraalink.hub.ui.road.rememberSpeedLimitKmh
import dev.caraalink.hub.ui.rememberHubNow
import dev.caraalink.hub.ui.theme.Hub
import dev.caraalink.hub.ui.theme.HubGlass
import dev.caraalink.hub.ui.theme.HubGlassStyle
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
fun HubOverlayBar(
    onHome: () -> Unit,
    modifier: Modifier = Modifier,
    onSwitchLayout: (() -> Unit)? = null,
    onFlip: (() -> Unit)? = null,
    onCollapse: (() -> Unit)? = null,
    side: AaBarSide = AaBarSide.LEFT,
    grip: (@Composable () -> Unit)? = null,
) {
    val drive by HubServices.drive.state.collectAsState()
    val next by HubServices.prayer.next.collectAsState()
    val road by HubServices.road.road.collectAsState()
    val s = LocalHubSettings.current
    HubOverlayBarContent(
        speedKmh = drive.speedKmh, limitKmh = rememberSpeedLimitKmh(), now = rememberHubNow(),
        roadLimitKmh = road.limitKmh.takeIf { s.camerasOn }, showPin = s.camerasOn,
        next = next, onHome = onHome, modifier = modifier, onSwitchLayout = onSwitchLayout,
        onFlip = onFlip, onCollapse = onCollapse, side = side, grip = grip,
    )
}

/**
 * The bar as the car shows it: the full bar, or (collapsed) one round clay Hub chip. The chip expands the bar
 * again. Both can be dragged anywhere over Android Auto with [drag], the bar by its grip.
 */
@Composable
fun HubBarChrome(
    onHome: () -> Unit,
    side: AaBarSide,
    collapsed: Boolean,
    onSwitchLayout: (() -> Unit)? = null,
    onFlip: (() -> Unit)? = null,
    onCollapse: ((Boolean) -> Unit)? = null,
    drag: BarDrag? = null,
) {
    val pad = AaChrome.barPadding()
    if (collapsed && onCollapse != null) {
        HubGlass(
            pad.size(72.dp).testTag("aa_bar_chip")
                .barDrag(drag)
                .pointerInput(Unit) { detectTapGestures { onCollapse(false) } },
            radius = 36.dp, contentAlignment = Alignment.Center,
        ) { HubIcon(HubIcons.Home, tint = Hub.colors.textStrong, size = 44.dp) }
    } else {
        HubOverlayBar(
            onHome, pad, onSwitchLayout = onSwitchLayout, onFlip = onFlip,
            onCollapse = onCollapse?.let { c -> { c(true) } }, side = side,
            grip = drag?.let { d -> { DragGrip(Modifier.barDrag(d)) } },
        )
    }
}

/**
 * Tells [mover] when a drag on this element starts, moves and ends, and consumes it so Android Auto never sees
 * it. A touch that never passes the touch slop is left alone, so a tap still works. The mover reads the finger
 * from [FingerFrame], not from Compose.
 */
private fun Modifier.barDrag(mover: BarDrag?): Modifier {
    if (mover == null) return this
    return pointerInput(mover) {
        awaitEachGesture {
            val down = awaitFirstDown(requireUnconsumed = false)
            val past = awaitTouchSlopOrCancellation(down.id) { change, _ -> change.consume() } ?: return@awaitEachGesture
            mover.start()
            mover.move()
            // Every event, not only "moved" ones: the bar follows the finger, so in the bar's own coordinates
            // the finger often seems to stand still (Compose's drag() would skip those).
            do {
                val change = awaitPointerEvent().changes.firstOrNull { it.id == past.id } ?: break
                change.consume()
                mover.move()
            } while (change.pressed)
            mover.end()
        }
    }
}

/** Six dots: hold here to move the bar. */
@Composable
private fun DragGrip(modifier: Modifier) {
    val description = stringResource(R.string.hub_aa_bar_move)
    val dot = Hub.colors.label
    Box(
        modifier.size(width = 34.dp, height = 60.dp).testTag("aa_bar_grip").semantics { contentDescription = description },
        contentAlignment = Alignment.Center,
    ) {
        androidx.compose.foundation.Canvas(Modifier.size(width = 12.dp, height = 22.dp)) {
            val r = 2.dp.toPx()
            for (col in 0..1) for (row in 0..2) {
                drawCircle(dot, r, Offset(r + col * (size.width - 2 * r), r + row * (size.height - 2 * r) / 2))
            }
        }
    }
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
    onFlip: (() -> Unit)? = null,
    onCollapse: (() -> Unit)? = null,
    side: AaBarSide = AaBarSide.LEFT,
    grip: (@Composable () -> Unit)? = null,
    roadLimitKmh: Int? = null,
    showPin: Boolean = false,
) {
    val c = Hub.colors
    val over = speedKmh > limitKmh
    Row(
        modifier.height(AaLayouts.BAR_HEIGHT_DP.dp)
            .drawBehind { frostedPill(c.glass, if (over) c.hot else null) }
            .pointerInput(Unit) { detectTapGestures { } }
            .padding(start = if (grip != null) 4.dp else 26.dp, end = 8.dp)
            .testTag("aa_overlay_bar"),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(18.dp),
    ) {
        grip?.invoke()
        Row(verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(6.dp),
            modifier = Modifier.testTag("aa_bar_speed")) {
            Text(localDigits(speedKmh.roundToInt().toString()),
                style = Hub.type.number.copy(fontSize = 40.sp, lineHeight = 42.sp, fontWeight = FontWeight.Bold).numerals(hot = over),
                modifier = Modifier.tightLine(44.dp))
            Text(stringResource(R.string.hub_aa_kmh), style = Hub.type.label.copy(fontSize = 14.sp),
                color = c.label, modifier = Modifier.padding(bottom = 4.dp))
        }
        // The road's limit sign (WS7), only when the offline data knows it.
        roadLimitKmh?.let { LimitSign(it, 46.dp) }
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
        EqButton(height = 52.dp, showLabel = false)
        // One touch saves a speed camera here (WS7, agreed with Amr), with a 5 s undo.
        if (showPin) RadarPinButton(height = 66.dp, width = 96.dp)
        onFlip?.let { GlyphButton("⇄", R.string.hub_aa_bar_flip, "aa_bar_flip", onClick = it) }
        // The fold handle points to the corner the chip will sit in.
        onCollapse?.let { GlyphButton(if (side == AaBarSide.RIGHT) "›" else "‹", R.string.hub_aa_bar_collapse, "aa_bar_collapse", onClick = it) }
    }
}

/** The look's frosted bar: base, ring, a sheen at the top, deep shadow (red glow over the limit). */
private fun androidx.compose.ui.graphics.drawscope.DrawScope.frostedPill(style: HubGlassStyle, glow: Color?) {
    val r = size.height / 2
    softShadow(style.barShadow, r, blur = 24.dp.toPx(), offsetY = 12.dp.toPx(), spread = -8.dp.toPx())
    if (glow != null) softShadow(glow.copy(alpha = 0.5f * style.glowStrength), r, blur = 18.dp.toPx(), spread = 2.dp.toPx())
    drawRoundRect(style.bar, cornerRadius = CornerRadius(r))
    drawRoundRect(Brush.verticalGradient(0f to style.sheen.copy(alpha = 0.07f), 0.6f to style.sheen.copy(alpha = 0.015f)),
        cornerRadius = CornerRadius(r))
    val sw = 1.dp.toPx()
    drawRoundRect(style.barRing, Offset(sw / 2, sw / 2), Size(size.width - sw, size.height - sw),
        CornerRadius(r - sw / 2), style = Stroke(sw))
    drawLine(Brush.horizontalGradient(listOf(Color.Transparent, style.sheen.copy(alpha = 0.16f), Color.Transparent)),
        Offset(r, sw * 1.5f), Offset(size.width - r, sw * 1.5f), sw)
}

@Composable
private fun Divider() {
    Box(Modifier.width(1.dp).height(30.dp).background(
        Brush.verticalGradient(listOf(Color.Transparent, Hub.colors.ink.copy(alpha = 0.16f), Color.Transparent)),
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

