package dev.caraalink.hub.ui.theme

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.caraalink.R
import kotlin.math.min
import kotlin.math.roundToInt

// Shared car-screen widgets. Every Hub screen builds from these, so the three themes stay consistent.

/** "١٢٣" when the UI is Arabic, "123" otherwise. */
@Composable
fun localDigits(text: String): String =
    if (LocalConfiguration.current.locales[0]?.language == "ar") arabicDigits(text) else text

fun arabicDigits(text: String): String = buildString(text.length) {
    for (c in text) append(if (c in '0'..'9') '٠' + (c - '0') else if (c == '.') '٫' else c)
}

/** Press feedback from the prototype: shrink a little while the finger is down. */
fun Modifier.hubClickable(role: Role = Role.Button, onClick: () -> Unit): Modifier = composed {
    val source = remember { MutableInteractionSource() }
    val pressed by source.collectIsPressedAsState()
    this
        .scale(if (pressed) 0.96f else 1f)
        .clickable(interactionSource = source, indication = null, role = role, onClick = onClick)
}

/** The prototype's glass card: 5% white, hairline border, 22 radius. Clickable when [onClick] is set. */
@Composable
fun HubCard(
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null,
    background: Color? = null,
    borderColor: Color? = null,
    contentAlignment: Alignment = Alignment.TopStart,
    content: @Composable BoxScope.() -> Unit,
) {
    val c = Hub.colors
    val shape = RoundedCornerShape(HubDimens.CardRadius)
    var m = modifier.clip(shape).background(background ?: c.card).border(1.dp, borderColor ?: c.cardBorder, shape)
    if (onClick != null) m = m.hubClickable(onClick = onClick)
    Box(m, contentAlignment = contentAlignment, content = content)
}

/**
 * 270-degree speed arc from the prototype: theme gradient up to 160 km/h, all red once over [limitKmh].
 * [size] is the square it draws in; the number and unit scale with it.
 */
@Composable
fun SpeedGauge(speedKmh: Float, limitKmh: Int, size: Dp, modifier: Modifier = Modifier, maxKmh: Float = 160f) {
    val c = Hub.colors
    val over = speedKmh > limitKmh
    val fraction = (speedKmh / maxKmh).coerceIn(0f, 1f)
    Box(modifier.size(size).testTag("speed_gauge"), contentAlignment = Alignment.Center) {
        Canvas(Modifier.fillMaxSize()) {
            val stroke = this.size.minDimension * 0.07f
            val inset = stroke / 2 + this.size.minDimension * 0.09f
            val arcSize = Size(this.size.width - 2 * inset, this.size.height - 2 * inset)
            val topLeft = Offset(inset, inset)
            drawArc(c.track, 135f, 270f, false, topLeft, arcSize, style = Stroke(stroke, cap = StrokeCap.Round))
            if (speedKmh > 0.5f) {
                val brush = if (over) Brush.linearGradient(listOf(c.hot, c.hot))
                else Brush.sweepGradient(0f to c.accent1, 0.52f to c.accent2, 0.75f to c.hot, center = center)
                // The sweep gradient starts at 3 o'clock; turn it so its start sits at the arc's start.
                rotate(135f) {
                    drawArc(brush, 0f, 270f * fraction, false, topLeft, arcSize, style = Stroke(stroke, cap = StrokeCap.Round))
                }
            }
        }
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(
                localDigits(speedKmh.roundToInt().toString()),
                style = Hub.type.display.copy(fontSize = (size.value * 0.27f).sp),
                color = if (over) c.hot else c.textStrong,
            )
            Text(
                stringResource(R.string.hub_gauge_unit),
                style = Hub.type.caption.copy(fontSize = (size.value * 0.06f).coerceAtLeast(12f).sp),
                color = c.muted,
            )
        }
    }
}

/** Rounded capsule used for the next-prayer line and small status chips. */
@Composable
fun Pill(
    modifier: Modifier = Modifier,
    accent: Color = Hub.colors.accent2,
    onClick: (() -> Unit)? = null,
    content: @Composable () -> Unit,
) {
    val shape = RoundedCornerShape(40.dp)
    var m = modifier.clip(shape).background(accent.copy(alpha = 0.13f)).border(1.dp, accent.copy(alpha = 0.33f), shape)
    if (onClick != null) m = m.hubClickable(onClick = onClick)
    Row(
        m.defaultMinSize(minHeight = 48.dp).padding(horizontal = 24.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) { content() }
}

/** A Home dock tile: coloured icon square over a label, optional small badge line. */
@Composable
fun Tile(
    icon: String,
    label: String,
    color: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    badge: String? = null,
    tag: String? = null,
) {
    HubCard(
        modifier.defaultMinSize(minWidth = HubDimens.MinTouch, minHeight = HubDimens.MinTouch)
            .then(if (tag != null) Modifier.testTag(tag) else Modifier),
        onClick = onClick, contentAlignment = Alignment.Center,
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Box(
                Modifier.size(50.dp).clip(RoundedCornerShape(15.dp)).background(color),
                contentAlignment = Alignment.Center,
            ) { Text(icon, fontSize = 24.sp) }
            Text(label, style = Hub.type.label, color = Hub.colors.textStrong)
            if (badge != null) Text(badge, style = Hub.type.caption.copy(fontSize = 12.sp), color = Hub.colors.warn)
        }
    }
}

/** The prototype's 64x64 back card, top-left corner of every secondary screen. */
@Composable
fun BackButton(onClick: () -> Unit, modifier: Modifier = Modifier) {
    val label = stringResource(R.string.hub_back)
    HubCard(modifier.size(HubDimens.MinTouch).testTag("hub_back"), onClick = onClick, contentAlignment = Alignment.Center) {
        Text("‹", fontSize = 30.sp, color = Hub.colors.textStrong, fontWeight = FontWeight.Bold)
        Text(label, Modifier.size(0.dp)) // spoken label for accessibility, takes no space
    }
}

/** Red inner glow and "slow down" banner over any screen while [visible] (C-4). Draw it last, on top. */
@Composable
fun BoxScope.OverLimitEdge(visible: Boolean, limitKmh: Int) {
    if (!visible) return
    val c = Hub.colors
    Box(
        Modifier.matchParentSize().testTag("over_limit_edge").background(
            Brush.radialGradient(0.62f to Color.Transparent, 1f to c.hot.copy(alpha = 0.66f), radius = 1000f,
                center = Offset(640f, 360f)),
        ),
    )
    Box(
        Modifier.align(Alignment.BottomCenter).padding(bottom = 22.dp).clip(RoundedCornerShape(30.dp))
            .background(c.hot).padding(horizontal = 26.dp, vertical = 10.dp).testTag("over_limit_banner"),
    ) {
        Text(
            stringResource(R.string.hub_slow_down, localDigits(limitKmh.toString())),
            style = Hub.type.body.copy(fontWeight = FontWeight.ExtraBold), color = Color.White,
        )
    }
}

/** Stand-in for a screen its workstream has not built yet: title, what it will show, and a way back. */
@Composable
fun HubPlaceholder(title: String, note: String, onBack: () -> Unit) {
    Box(Modifier.fillMaxSize()) {
        BackButton(onBack, Modifier.align(Alignment.TopStart).padding(start = 22.dp, top = 20.dp))
        Text(
            title, style = Hub.type.title, color = Hub.colors.textStrong,
            modifier = Modifier.align(Alignment.TopEnd).padding(end = 30.dp, top = 24.dp),
        )
        HubCard(Modifier.align(Alignment.Center).padding(40.dp), contentAlignment = Alignment.Center) {
            Text(
                note, style = Hub.type.heading, color = Hub.colors.muted, textAlign = TextAlign.Center,
                modifier = Modifier.padding(horizontal = 48.dp, vertical = 36.dp),
            )
        }
    }
}

/** Scale that makes the design canvas at least 1280x720 prototype px on a screen of [widthPx]x[heightPx]. */
fun hubCanvasScale(widthPx: Int, heightPx: Int): Float =
    min(widthPx / HubDimens.CanvasWidth.value, heightPx / HubDimens.CanvasHeight.value).coerceAtLeast(0.1f)
