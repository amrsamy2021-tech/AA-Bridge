package dev.caraalink.hub.ui.theme

import androidx.compose.foundation.Canvas
import android.graphics.BlurMaskFilter
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.graphics.vector.rememberVectorPainter
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.ExperimentalTextApi
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import dev.caraalink.hub.ui.LocalHubTicks
import kotlin.math.cos
import kotlin.math.sin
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
import dev.caraalink.hub.calc.Digits
import java.util.Locale
import kotlin.math.min
import kotlin.math.roundToInt

// Shared car-screen widgets. Every Hub screen builds from these, so the three themes stay consistent.

/**
 * Every number on the car screens in Western digits, whatever the UI language (Amr, 2026-12-05): "72", not
 * "٧٢". Wrap any text with numbers in it; digits the system localised (ICU, Maps) are turned back to 0-9.
 * See [Digits] for the non-Compose helpers and [hubLocale] for formatters.
 */
@Composable
fun localDigits(text: String): String = Digits.latinDigits(text)

/**
 * Wraps [text] in a first-strong Unicode isolate (FSI … PDI), so a run in the other script keeps its own order
 * inside the line: "26 جمادى الآخرة 1448" in an English line no longer shows as "26 1448 جمادى الآخرة".
 */
fun bidiIsolate(text: String): String = "\u2068$text\u2069"

/** The UI locale with Latin numbering, for NumberFormat / String.format / DateTimeFormatter. */
@Composable
fun hubLocale(): Locale = Digits.latnLocale(LocalConfiguration.current.locales[0] ?: Locale.getDefault())

/** Press feedback from the prototype: shrink a little while the finger is down. */
fun Modifier.hubClickable(role: Role = Role.Button, onClick: () -> Unit): Modifier = composed {
    val source = remember { MutableInteractionSource() }
    val pressed by source.collectIsPressedAsState()
    this
        .scale(if (pressed) 0.96f else 1f)
        .clickable(interactionSource = source, indication = null, role = role, onClick = onClick)
}

/** Older name for [HubGlass]; [background] becomes the active ("hot") colour. Prefer HubGlass. */
@Composable
fun HubCard(
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null,
    background: Color? = null,
    @Suppress("UNUSED_PARAMETER") borderColor: Color? = null,
    contentAlignment: Alignment = Alignment.TopStart,
    content: @Composable BoxScope.() -> Unit,
) = HubGlass(modifier, onClick, hot = background, contentAlignment = contentAlignment, content = content)

/** The gauge's startup sweep runs once per link-up (PLAN §9); the session resets it when the phone connects. */
object GaugeIntro {
    @Volatile var played: Boolean = false
    fun reset() { played = false }
}

/**
 * The dark instrument well behind every dial and the Welcome medallion: dark in every look, like the styled
 * gauge faces, so the lit ticks and the value arc read the same by day and by night.
 */
fun dialWell(center: Offset, radius: Float): Brush =
    Brush.radialGradient(0f to Color(0xFF16222E), 0.6f to Color(0xFF070B10), 1f to Color(0xFF030508), center = center, radius = radius)

private const val GAUGE_START = 135f
private const val GAUGE_SPAN = 270f

/**
 * The instrument speed gauge (PLAN §9): dark dial with a gradient bezel, 33 ticks every 5 km/h over 270°
 * (majors every 20 with labels), ticks up to the current speed lit in accent two (red over the limit), a
 * glowing a1→a2 value arc with a white tip, and a red limit tick outside the ring. [intro] = do the startup
 * sweep 0 → 160 → current (0.6 s, ease-out) the first time after link-up.
 */
@Composable
fun SpeedGauge(
    speedKmh: Float, limitKmh: Int, size: Dp, modifier: Modifier = Modifier, maxKmh: Float = 160f, intro: Boolean = false,
) = OnDarkSurface { SpeedDial(speedKmh, limitKmh, size, modifier, maxKmh, intro) }

/** [SpeedGauge]'s dial, always in the dark look: an instrument well, on the light screen too. */
@OptIn(ExperimentalTextApi::class)
@Composable
private fun SpeedDial(speedKmh: Float, limitKmh: Int, size: Dp, modifier: Modifier, maxKmh: Float, intro: Boolean) {
    val c = Hub.colors
    val over = speedKmh > limitKmh
    val animate = intro && LocalHubTicks.current && !rememberReducedMotion() && !GaugeIntro.played
    val sweep = remember { Animatable(0f) }
    var sweeping by remember { mutableStateOf(animate) }
    if (animate) {
        LaunchedEffect(Unit) {
            GaugeIntro.played = true
            sweep.animateTo(maxKmh, tween(300, easing = { t -> 1f - (1f - t) * (1f - t) * (1f - t) }))
            sweep.animateTo(speedKmh, tween(300, easing = { t -> 1f - (1f - t) * (1f - t) * (1f - t) }))
            sweeping = false
        }
    }
    val glided = dev.caraalink.hub.ui.speedo.rememberGlidingSpeed(speedKmh) // PLAN §8 row 24
    val shown = if (sweeping) sweep.value else glided
    val fraction = (shown / maxKmh).coerceIn(0f, 1f)
    val measurer = rememberTextMeasurer()
    val labelStyle = Hub.type.caption.copy(fontSize = (size.value * 0.042f).sp, color = c.label, fontFeatureSettings = "tnum")
    val labels = (0..maxKmh.toInt() step 20).map { localDigits(it.toString()) }
    Box(modifier.size(size).testTag("speed_gauge"), contentAlignment = Alignment.Center) {
        Canvas(Modifier.fillMaxSize()) {
            val r = this.size.minDimension / 2
            val ctr = center
            // Dial and bezel.
            drawCircle(dialWell(ctr, r), r * 0.98f, ctr)
            drawCircle(
                Brush.sweepGradient(listOf(Color.White.copy(alpha = 0.22f), Color.White.copy(alpha = 0.04f), Color.White.copy(alpha = 0.16f), Color.White.copy(alpha = 0.03f), Color.White.copy(alpha = 0.22f)), ctr),
                r * 0.98f, ctr, style = Stroke(r * 0.012f),
            )
            // Inner disc.
            drawCircle(Color.White.copy(alpha = 0.06f), r * 0.6f, ctr, style = Stroke(1.dp.toPx()))
            // Ticks.
            val lit = if (over) c.hot else c.accent2
            for (i in 0..32) {
                val v = i * 5f
                val ang = Math.toRadians((GAUGE_START + GAUGE_SPAN * v / maxKmh).toDouble())
                val major = i % 4 == 0
                val r1 = r * 0.84f
                val r2 = r * (if (major) 0.74f else 0.78f)
                val on = v <= shown + 0.01f && shown > 0.5f
                val col = if (on) lit else Color.White.copy(alpha = if (major) 0.45f else 0.2f)
                drawLine(
                    col, Offset(ctr.x + r1 * cos(ang).toFloat(), ctr.y + r1 * sin(ang).toFloat()),
                    Offset(ctr.x + r2 * cos(ang).toFloat(), ctr.y + r2 * sin(ang).toFloat()),
                    if (major) r * 0.018f else r * 0.011f, StrokeCap.Round,
                )
                if (major) {
                    val lr = r * 0.64f
                    val t = measurer.measure(labels[i / 4], labelStyle)
                    drawText(t, topLeft = Offset(ctr.x + lr * cos(ang).toFloat() - t.size.width / 2f, ctr.y + lr * sin(ang).toFloat() - t.size.height / 2f))
                }
            }
            // Limit tick outside the ring.
            val la = Math.toRadians((GAUGE_START + GAUGE_SPAN * (limitKmh / maxKmh).coerceIn(0f, 1f)).toDouble())
            drawLine(c.hot, Offset(ctr.x + r * 0.88f * cos(la).toFloat(), ctr.y + r * 0.88f * sin(la).toFloat()),
                Offset(ctr.x + r * 0.97f * cos(la).toFloat(), ctr.y + r * 0.97f * sin(la).toFloat()), r * 0.022f, StrokeCap.Round)
            // Value arc: blurred copy under a crisp arc, then the tip.
            if (fraction > 0.003f) {
                val ar = r * 0.93f
                val tl = Offset(ctr.x - ar, ctr.y - ar)
                val sz = Size(ar * 2, ar * 2)
                val brush = if (over) Brush.sweepGradient(listOf(c.hot, c.hot), ctr)
                else Brush.sweepGradient(0f to c.accent1, 0.75f to c.accent2, 1f to c.accent1, center = ctr)
                drawIntoCanvas { canvas ->
                    val p = Paint().asFrameworkPaint().apply {
                        isAntiAlias = true; style = android.graphics.Paint.Style.STROKE; strokeWidth = r * 0.06f
                        strokeCap = android.graphics.Paint.Cap.ROUND
                        color = (if (over) c.hot else c.accent2).copy(alpha = 0.9f).toArgb()
                        maskFilter = BlurMaskFilter(7.dp.toPx(), BlurMaskFilter.Blur.NORMAL)
                    }
                    canvas.nativeCanvas.drawArc(tl.x, tl.y, tl.x + sz.width, tl.y + sz.height, GAUGE_START, GAUGE_SPAN * fraction, false, p)
                }
                rotate(GAUGE_START, ctr) {
                    drawArc(brush, 0f, GAUGE_SPAN * fraction, false, tl, sz, style = Stroke(4.dp.toPx(), cap = StrokeCap.Round))
                }
                val ta = Math.toRadians((GAUGE_START + GAUGE_SPAN * fraction).toDouble())
                val tip = Offset(ctr.x + ar * cos(ta).toFloat(), ctr.y + ar * sin(ta).toFloat())
                drawCircle(Brush.radialGradient(listOf(Color.White.copy(alpha = 0.7f), Color.Transparent), tip, r * 0.07f), r * 0.07f, tip)
                drawCircle(Color.White, r * 0.028f, tip)
            }
        }
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(
                localDigits(shown.roundToInt().toString()),
                style = Hub.type.number.copy(fontSize = (size.value * 0.27f).sp).numerals(hot = over),
            )
            Text(
                stringResource(R.string.hub_gauge_unit),
                style = Hub.type.label.copy(fontSize = (size.value * 0.05f).coerceAtLeast(12f).sp),
                color = c.label,
            )
        }
    }
}

/**
 * Compass on the gauge's dial (PLAN §9): 72 ticks, N on top, gold needle with glow, Kaaba marker on the rim
 * at [bearingDeg] (degrees from true north).
 */
@Composable
fun CompassDial(bearingDeg: Double, size: Dp, modifier: Modifier = Modifier) = OnDarkSurface { Compass(bearingDeg, size, modifier) }

/** [CompassDial]'s face, always in the dark look like the speed dial. */
@OptIn(ExperimentalTextApi::class)
@Composable
private fun Compass(bearingDeg: Double, size: Dp, modifier: Modifier) {
    val c = Hub.colors
    val measurer = rememberTextMeasurer()
    val nStyle = Hub.type.label.copy(fontSize = (size.value * 0.09f).sp, color = c.label)
    val kaaba = rememberVectorPainter(HubIcons.Kaaba)
    Canvas(modifier.size(size).testTag("compass_dial")) {
        val r = this.size.minDimension / 2
        val ctr = center
        drawCircle(dialWell(ctr, r), r * 0.98f, ctr)
        drawCircle(Brush.sweepGradient(listOf(Color.White.copy(alpha = 0.22f), Color.White.copy(alpha = 0.04f), Color.White.copy(alpha = 0.22f)), ctr), r * 0.98f, ctr, style = Stroke(r * 0.015f))
        for (i in 0 until 72) {
            val ang = Math.toRadians(i * 5.0 - 90)
            val major = i % 18 == 0
            val r1 = r * 0.9f
            val r2 = r * (if (major) 0.78f else if (i % 2 == 0) 0.83f else 0.86f)
            drawLine(Color.White.copy(alpha = if (major) 0.5f else 0.18f),
                Offset(ctr.x + r1 * cos(ang).toFloat(), ctr.y + r1 * sin(ang).toFloat()),
                Offset(ctr.x + r2 * cos(ang).toFloat(), ctr.y + r2 * sin(ang).toFloat()), r * 0.014f, StrokeCap.Round)
        }
        val t = measurer.measure("N", nStyle)
        drawText(t, topLeft = Offset(ctr.x - t.size.width / 2f, ctr.y - r * 0.68f - t.size.height / 2f))
        rotate(bearingDeg.toFloat(), ctr) {
            val tip = Offset(ctr.x, ctr.y - r * 0.66f)
            softShadow(Color(0xFFE08A1E).copy(alpha = 0.6f), r * 0.03f, r * 0.08f, rectSize = Size(r * 0.05f, r * 0.66f), topLeft = Offset(ctr.x - r * 0.025f, tip.y))
            drawLine(Brush.linearGradient(listOf(Color(0xFFFFD98A), Color(0xFFE08A1E)), tip, ctr), tip, ctr, r * 0.045f, StrokeCap.Round)
            drawLine(Color.White.copy(alpha = 0.25f), ctr, Offset(ctr.x, ctr.y + r * 0.3f), r * 0.03f, StrokeCap.Round)
            // Kaaba marker on the rim.
            val k = r * 0.16f
            translate(ctr.x - k / 2, ctr.y - r * 0.97f) {
                with(kaaba) { draw(Size(k, k), colorFilter = ColorFilter.tint(Color(0xFFFFD98A))) }
            }
        }
        drawCircle(Color(0xFFFFD98A), r * 0.05f, ctr)
    }
}

/** Glass capsule for the next-prayer line and status chips: the look's pill glass with an [accent] ring and glow. */
@Composable
fun Pill(
    modifier: Modifier = Modifier,
    accent: Color = Hub.colors.accent2,
    onClick: (() -> Unit)? = null,
    content: @Composable () -> Unit,
) {
    val glass = Hub.colors.glass
    var m = modifier.drawWithContent {
        val r = size.height / 2
        softShadow(accent.copy(alpha = 0.35f * glass.glowStrength), r, blur = 16.dp.toPx())
        drawRoundRect(glass.pill, cornerRadius = CornerRadius(r))
        drawRoundRect(Brush.verticalGradient(listOf(accent.copy(alpha = 0.16f), accent.copy(alpha = 0.04f))), cornerRadius = CornerRadius(r))
        drawRoundRect(accent.copy(alpha = 0.5f), cornerRadius = CornerRadius(r), style = Stroke(1.dp.toPx()))
        drawContent()
    }
    if (onClick != null) m = m.hubClickable(onClick = onClick)
    Row(
        m.defaultMinSize(minHeight = 48.dp).padding(horizontal = 26.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) { content() }
}

/** A dock tile: glass panel, glossy [HubChip] with the swappable [glyph], label, optional badge. */
@Composable
fun Tile(
    glyph: HubGlyph,
    label: String,
    color: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    badge: (@Composable () -> Unit)? = null,
    tag: String? = null,
) {
    HubGlass(
        modifier.defaultMinSize(minWidth = HubDimens.MinTouch, minHeight = HubDimens.MinTouch)
            .then(if (tag != null) Modifier.testTag(tag) else Modifier),
        onClick = onClick, radius = HubDimens.CardRadiusSmall, contentAlignment = Alignment.Center,
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
            HubChip(glyph, color, size = 50.dp)
            Text(label, style = Hub.type.label.copy(fontWeight = FontWeight.Bold), color = Hub.colors.textStrong)
        }
        if (badge != null) Box(Modifier.align(Alignment.TopStart).padding(10.dp)) { badge() }
    }
}

/** Older emoji tile, kept so unported screens compile. Emoji are not allowed on the car screen: use the [HubGlyph] one. */
@Deprecated("Use Tile(glyph = HubGlyph.…)")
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
    HubGlass(
        modifier.defaultMinSize(minWidth = HubDimens.MinTouch, minHeight = HubDimens.MinTouch)
            .then(if (tag != null) Modifier.testTag(tag) else Modifier),
        onClick = onClick, radius = HubDimens.CardRadiusSmall, contentAlignment = Alignment.Center,
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Box(Modifier.size(50.dp).clip(RoundedCornerShape(16.dp)).background(color), contentAlignment = Alignment.Center) {
                Text(icon, fontSize = 24.sp)
            }
            Text(label, style = Hub.type.label, color = Hub.colors.textStrong)
            if (badge != null) Text(badge, style = Hub.type.caption.copy(fontSize = 12.sp), color = Hub.colors.warn)
        }
    }
}

/** The 64x64 glass back button, top start of every secondary screen. */
@Composable
fun BackButton(onClick: () -> Unit, modifier: Modifier = Modifier) {
    val label = stringResource(R.string.hub_back)
    HubGlass(
        modifier.size(HubDimens.MinTouch).testTag("hub_back").semantics { contentDescription = label },
        onClick = onClick, radius = HubDimens.CardRadiusSmall, contentAlignment = Alignment.Center,
    ) { HubIcon(HubIcons.Back, tint = Hub.colors.textStrong, size = 28.dp) }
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
