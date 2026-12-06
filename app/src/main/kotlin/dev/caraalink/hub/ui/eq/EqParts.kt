package dev.caraalink.hub.ui.eq

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.caraalink.hub.audio.eq.EqBands
import dev.caraalink.hub.audio.eq.EqMath
import dev.caraalink.hub.ui.theme.Hub
import dev.caraalink.hub.ui.theme.HubColors
import dev.caraalink.hub.ui.theme.hubClickable
import dev.caraalink.hub.ui.theme.localDigits
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

private val CurveLeft = 44.dp
private val CurveRight = 30.dp
private val CurveTop = 22.dp
private val CurveBottom = 36.dp

/** dB value for a touch at [y] inside a curve of [height] px (top = +12, bottom = -12). */
internal fun curveDb(y: Float, height: Float, top: Float, bottom: Float): Int {
    val t = ((y - top) / (height - top - bottom)).coerceIn(0f, 1f)
    return EqBands.clamp((EqBands.MAX_DB - t * 2 * EqBands.MAX_DB).roundToInt())
}

/** Band nearest to a touch at [x]. */
internal fun curveBand(x: Float, width: Float, left: Float, right: Float): Int {
    val step = (width - left - right) / (EqBands.COUNT - 1)
    return ((x - left) / step).roundToInt().coerceIn(0, EqBands.COUNT - 1)
}

/**
 * The 10-band curve: smooth gradient line over a soft fill, a glowing handle per band. Drag any handle (or
 * anywhere in its column) up or down. Frequencies always run left to right, also in Arabic.
 */
@Composable
fun EqCurve(bands: List<Int>, enabled: Boolean, onBand: (index: Int, db: Int) -> Unit, modifier: Modifier = Modifier) {
    val c = Hub.colors
    val measurer = rememberTextMeasurer()
    val onBandNow by rememberUpdatedState(onBand)
    val labelStyle = TextStyle(color = c.label, fontSize = 13.sp)
    val hzStyle = TextStyle(color = c.subtle, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
        Canvas(
            modifier.testTag("eq_curve").pointerInput(Unit) {
                val l = CurveLeft.toPx(); val r = CurveRight.toPx(); val t = CurveTop.toPx(); val b = CurveBottom.toPx()
                awaitEachGesture {
                    val down = awaitFirstDown()
                    val band = curveBand(down.position.x, size.width.toFloat(), l, r)
                    onBandNow(band, curveDb(down.position.y, size.height.toFloat(), t, b))
                    down.consume()
                    while (true) {
                        val event = awaitPointerEvent()
                        val change = event.changes.firstOrNull { it.id == down.id } ?: break
                        if (!change.pressed) break
                        onBandNow(band, curveDb(change.position.y, size.height.toFloat(), t, b))
                        change.consume()
                    }
                }
            },
        ) {
            val l = CurveLeft.toPx(); val r = size.width - CurveRight.toPx()
            val top = CurveTop.toPx(); val bottom = size.height - CurveBottom.toPx()
            val x = { i: Int -> l + (r - l) * i / (EqBands.COUNT - 1) }
            val y = { db: Float -> top + (bottom - top) * (EqBands.MAX_DB - db) / (2f * EqBands.MAX_DB) }
            val dim = if (enabled) 1f else 0.3f

            listOf(12, 6, 0, -6, -12).forEach { v ->
                val yy = y(v.toFloat())
                drawLine(
                    c.ink.copy(alpha = if (v == 0) 0.18f else 0.06f), Offset(l, yy), Offset(r, yy), 1.dp.toPx(),
                    pathEffect = if (v == 0) null else PathEffect.dashPathEffect(floatArrayOf(3.dp.toPx(), 6.dp.toPx())),
                )
                val text = measurer.measure(if (v > 0) "+$v" else "$v", labelStyle)
                drawText(text, topLeft = Offset(l - 10.dp.toPx() - text.size.width, yy - text.size.height / 2f))
            }

            val pts = bands.mapIndexed { i, v -> Offset(x(i), y(v.toFloat())) }
            val line = Path().apply {
                moveTo(pts[0].x, pts[0].y)
                for (i in 1 until pts.size) {
                    val (p0, p1) = pts[i - 1] to pts[i]
                    val m = (p1.x - p0.x) / 2
                    cubicTo(p0.x + m, p0.y, p1.x - m, p1.y, p1.x, p1.y)
                }
            }
            val area = Path().apply { addPath(line); lineTo(r, bottom); lineTo(l, bottom); close() }
            drawPath(area, Brush.verticalGradient(listOf(c.accent2.copy(alpha = 0.45f * dim), c.accent1.copy(alpha = 0f)), top, bottom))
            val lineBrush = Brush.horizontalGradient(listOf(c.accent1, c.accent2), l, r)
            drawPath(line, lineBrush, alpha = 0.25f * dim, style = Stroke(12.dp.toPx(), cap = StrokeCap.Round))
            drawPath(line, lineBrush, alpha = dim, style = Stroke(3.5.dp.toPx(), cap = StrokeCap.Round))

            pts.forEachIndexed { i, p ->
                drawLine(c.ink.copy(alpha = 0.07f), Offset(p.x, top), Offset(p.x, bottom), 6.dp.toPx(), cap = StrokeCap.Round)
                drawCircle(c.accent2.copy(alpha = 0.25f * dim), 22.dp.toPx(), p)
                drawCircle(c.control, 15.dp.toPx(), p)
                drawCircle(c.accent2.copy(alpha = dim), 15.dp.toPx(), p, style = Stroke(3.dp.toPx()))
                drawCircle(c.textStrong, 5.dp.toPx(), p)
                val hz = measurer.measure(EqBands.label(i), hzStyle)
                drawText(hz, topLeft = Offset(p.x - hz.size.width / 2f, size.height - hz.size.height - 4.dp.toPx()))
            }
        }
    }
}

/**
 * A ring knob, 0-100: tap steps +15 (wrapping to 0, as in the prototype), drag up or down to set it finely.
 */
@Composable
fun EqKnob(label: String, value: Int, color: Color, tag: String, onChange: (Int) -> Unit, size: Dp = 118.dp) {
    val c = Hub.colors
    val valueNow by rememberUpdatedState(value)
    val onChangeNow by rememberUpdatedState(onChange)
    Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Box(
            Modifier.size(size).testTag(tag)
                .pointerInput(Unit) { detectTapGestures { onChangeNow(if (valueNow + 15 > 100) 0 else valueNow + 15) } }
                .pointerInput(Unit) {
                    var acc = 0f
                    detectVerticalDragGestures(onDragStart = { acc = 0f }) { change, dy ->
                        acc -= dy
                        val steps = (acc / 3.dp.toPx()).toInt()
                        if (steps != 0) { acc -= steps * 3.dp.toPx(); onChangeNow((valueNow + steps).coerceIn(0, 100)) }
                        change.consume()
                    }
                },
            contentAlignment = Alignment.Center,
        ) {
            Canvas(Modifier.matchParentSize()) { drawKnob(value, color, c) }
            Text(
                localDigits(value.toString()), color = c.textStrong,
                style = Hub.type.heading.copy(fontWeight = FontWeight.Light, fontSize = (size.value * 0.2f).sp),
            )
        }
        Text(label, style = Hub.type.label.copy(fontWeight = FontWeight.Bold), color = c.textStrong)
    }
}

private fun DrawScope.drawKnob(value: Int, color: Color, c: HubColors) {
    val stroke = size.minDimension * 0.09f
    val radius = size.minDimension * 0.4f
    val topLeft = Offset(center.x - radius, center.y - radius)
    val arc = Size(radius * 2, radius * 2)
    drawArc(c.ink.copy(alpha = 0.08f), 135f, 270f, false, topLeft, arc, style = Stroke(stroke, cap = StrokeCap.Round))
    val sweep = 270f * value / 100f
    if (value > 0) {
        drawArc(color.copy(alpha = 0.3f), 135f, sweep, false, topLeft, arc, style = Stroke(stroke * 2f, cap = StrokeCap.Round))
        drawArc(color, 135f, sweep, false, topLeft, arc, style = Stroke(stroke, cap = StrokeCap.Round))
    }
    drawCircle(c.control, size.minDimension * 0.27f, center)
    drawCircle(c.ink.copy(alpha = 0.1f), size.minDimension * 0.27f, center, style = Stroke(1.dp.toPx()))
    val a = Math.toRadians((135f + sweep).toDouble())
    drawCircle(c.textStrong, size.minDimension * 0.06f, Offset(center.x + radius * cos(a).toFloat(), center.y + radius * sin(a).toFloat()))
}

/** The prototype's on/off pill. */
@Composable
fun EqSwitch(on: Boolean, tag: String, onChange: (Boolean) -> Unit) {
    val c = Hub.colors
    Box(
        Modifier.size(64.dp, 36.dp).shadow(if (on) 10.dp else 0.dp, RoundedCornerShape(20.dp), spotColor = c.accent2)
            .clip(RoundedCornerShape(20.dp))
            .background(if (on) Brush.horizontalGradient(listOf(c.accent1, c.accent2)) else SolidColor(c.ink.copy(alpha = 0.1f)))
            .hubClickable(Role.Switch) { onChange(!on) }.testTag(tag),
        contentAlignment = if (on) Alignment.CenterStart else Alignment.CenterEnd,
    ) {
        CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
            Box(Modifier.padding(4.dp).size(28.dp).clip(CircleShape).background(if (on) Color.White else c.textStrong))
        }
    }
}

/** Speed volume bars: +0 at 40 km/h up to +5 at 140; the bar for the current speed glows. */
@Composable
fun SpeedVolumeBars(enabled: Boolean, speedKmh: Float?, modifier: Modifier = Modifier, barUnit: Dp = 13.dp) {
    val green = Hub.colors.go
    val label = Hub.colors.label
    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
        Row(
            modifier.alpha(if (enabled) 1f else 0.35f).testTag("eq_speed_bars"),
            horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.Bottom,
        ) {
            listOf(40, 60, 80, 100, 120, 140).forEach { kmh ->
                val boost = EqMath.speedBoostDb(kmh.toFloat()).toInt()
                val current = speedKmh != null && speedKmh >= kmh && (speedKmh < kmh + 20 || kmh == 140)
                Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(5.dp)) {
                    Text("+$boost", fontSize = 13.sp, fontWeight = FontWeight.Bold, color = if (current) green else label)
                    Box(
                        Modifier.fillMaxWidth().height(12.dp + barUnit * boost)
                            .then(if (current) Modifier.shadow(12.dp, RoundedCornerShape(8.dp), spotColor = green, ambientColor = green) else Modifier.alpha(0.55f))
                            .clip(RoundedCornerShape(8.dp))
                            .background(Brush.verticalGradient(listOf(green, green.copy(alpha = 0.2f)))),
                    )
                    Text("$kmh", fontSize = 13.sp, color = label)
                }
            }
        }
    }
}

/** Left/right balance, -100..100: tap or drag; within ±8 of the middle it snaps to centre. */
@Composable
fun BalanceSlider(balance: Int, leftLabel: String, rightLabel: String, onChange: (Int) -> Unit, modifier: Modifier = Modifier) {
    val onChangeNow by rememberUpdatedState(onChange)
    val c = Hub.colors
    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
        Row(modifier, verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            Text(leftLabel, style = Hub.type.label.copy(fontWeight = FontWeight.Bold), color = c.textStrong)
            Box(
                Modifier.weight(1f).height(36.dp).testTag("eq_balance").pointerInput(Unit) {
                    fun set(x: Float) {
                        val raw = ((x / size.width) * 200f - 100f).roundToInt().coerceIn(-100, 100)
                        onChangeNow(if (abs(raw) < 8) 0 else raw)
                    }
                    awaitEachGesture {
                        val down = awaitFirstDown()
                        set(down.position.x); down.consume()
                        while (true) {
                            val ch = awaitPointerEvent().changes.firstOrNull { it.id == down.id } ?: break
                            if (!ch.pressed) break
                            set(ch.position.x); ch.consume()
                        }
                    }
                },
                contentAlignment = Alignment.CenterStart,
            ) {
                Box(Modifier.fillMaxWidth().height(6.dp).clip(RoundedCornerShape(6.dp)).background(c.ink.copy(alpha = 0.1f)))
                Canvas(Modifier.fillMaxWidth().height(36.dp)) {
                    drawLine(c.ink.copy(alpha = 0.25f), Offset(size.width / 2, 8.dp.toPx()), Offset(size.width / 2, size.height - 8.dp.toPx()), 2.dp.toPx())
                    val kx = size.width * (balance + 100) / 200f
                    drawCircle(c.accent2.copy(alpha = 0.35f), 19.dp.toPx(), Offset(kx, size.height / 2))
                    drawCircle(c.textStrong, 14.dp.toPx(), Offset(kx, size.height / 2))
                }
            }
            Text(rightLabel, style = Hub.type.label.copy(fontWeight = FontWeight.Bold), color = c.textStrong)
        }
    }
}

/** One preset chip; the active one is filled with the accent gradient. */
@Composable
fun PresetChip(text: String, selected: Boolean, tag: String, onClick: () -> Unit) {
    val c = Hub.colors
    val shape = RoundedCornerShape(16.dp)
    Box(
        Modifier.clip(shape)
            .background(if (selected) Brush.horizontalGradient(listOf(c.accent1, c.accent2)) else SolidColor(c.ink.copy(alpha = 0.05f)))
            .hubClickable(onClick = onClick).padding(horizontal = 18.dp, vertical = 9.dp).testTag(tag),
    ) {
        Text(text, fontSize = 17.sp, fontWeight = FontWeight.Bold, color = if (selected) Color.White else c.subtle)
    }
}

/** A tiny "sliders" glyph for the button that opens the equalizer. */
@Composable
fun EqGlyph(tint: Color, size: Dp = 20.dp) {
    Canvas(Modifier.size(size)) {
        val w = this.size.width; val h = this.size.height; val sw = w * 0.09f
        listOf(0.2f to 0.35f, 0.5f to 0.7f, 0.8f to 0.45f).forEach { (fx, knob) ->
            drawLine(tint.copy(alpha = 0.55f), Offset(w * fx, h * 0.1f), Offset(w * fx, h * 0.9f), sw, StrokeCap.Round)
            drawCircle(tint, w * 0.12f, Offset(w * fx, h * knob))
        }
    }
}
