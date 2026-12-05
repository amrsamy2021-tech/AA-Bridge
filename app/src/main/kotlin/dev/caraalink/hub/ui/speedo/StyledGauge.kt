package dev.caraalink.hub.ui.speedo

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.caraalink.R
import dev.caraalink.hub.ui.LocalHubTicks
import dev.caraalink.hub.ui.theme.GaugeIntro
import dev.caraalink.hub.ui.theme.Hub
import dev.caraalink.hub.ui.theme.SpeedGauge
import dev.caraalink.hub.ui.theme.rememberReducedMotion
import dev.caraalink.hub.ui.theme.tightLine
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

/** The four big speedometers (PLAN 8 #12), stored as `hub_speedo_style`. */
enum class SpeedoStyle(val key: String) {
    COCKPIT("cockpit"), RACE("race"), LUX("lux"), HUD("hud");

    fun next(): SpeedoStyle = entries[(ordinal + 1) % entries.size]

    companion object {
        const val PREF = "hub_speedo_style"
        fun of(key: String?): SpeedoStyle = entries.firstOrNull { it.key == key } ?: COCKPIT
    }
}

/** Geometry of the photoreal faces, on a 1000-unit square, angles clockwise from 12 o'clock. */
internal object FaceGeometry {
    const val MAX_KMH = 160f
    const val RACE_SPAN = 130f
    const val LUX_SPAN = 127.7f
    const val HUD_SPAN = 119f

    /** Angle for [kmh] on a dial spanning −[span]..+[span]. */
    fun angle(kmh: Float, span: Float): Float = -span + 2f * span * (kmh / MAX_KMH).coerceIn(0f, 1f)
}

/**
 * The selected speedometer. COCKPIT is the drawn [SpeedGauge]; RACE / LUX / HUD are Amr's dial faces
 * (res/drawable-nodpi/hub_gauge_*.jpg) with the speed drawn live on top. All sweep 0 → 160 → speed on first show.
 */
@Composable
fun StyledSpeedGauge(style: SpeedoStyle, speedKmh: Float, limitKmh: Int, size: Dp, modifier: Modifier = Modifier, intro: Boolean = false) {
    if (style == SpeedoStyle.COCKPIT) {
        SpeedGauge(speedKmh, limitKmh, size, modifier, intro = intro)
        return
    }
    val shown = rememberSweep(speedKmh, intro)
    val face = when (style) {
        SpeedoStyle.RACE -> R.drawable.hub_gauge_race
        SpeedoStyle.LUX -> R.drawable.hub_gauge_lux
        else -> R.drawable.hub_gauge_hud
    }
    Box(modifier.size(size).testTag("speed_gauge_${style.key}"), contentAlignment = Alignment.Center) {
        Image(painterResource(face), null, Modifier.fillMaxSize().clip(CircleShape), contentScale = ContentScale.Crop)
        Canvas(Modifier.fillMaxSize()) {
            val u = this.size.minDimension / 1000f
            when (style) {
                SpeedoStyle.RACE -> race(shown, limitKmh, u)
                SpeedoStyle.LUX -> lux(shown, limitKmh, u)
                else -> hud(shown, limitKmh, u)
            }
        }
        val kmh = shown.roundToInt().toString() // the faces use Latin numerals
        when (style) {
            SpeedoStyle.RACE -> CentreReadout(
                kmh, size, numberSize = 0.17f, offsetY = -0.01f,
                style = TextStyle(fontStyle = FontStyle.Italic, fontWeight = FontWeight.Black,
                    brush = Brush.verticalGradient(listOf(Color(0xFFFFF3B0), Color(0xFFFFC94A)))),
                unitColor = Color(0xFFCBD5E1),
            )
            SpeedoStyle.LUX -> LuxPill(kmh, size)
            else -> CentreReadout(
                kmh, size, numberSize = 0.15f, offsetY = 0f,
                style = TextStyle(fontWeight = FontWeight.ExtraLight, color = Color(0xFFE6FBFF)),
                unitColor = Color(0xFF5FD8F5),
            )
        }
    }
}

@Composable
private fun rememberSweep(speedKmh: Float, intro: Boolean): Float {
    val animate = intro && LocalHubTicks.current && !rememberReducedMotion() && !GaugeIntro.played
    val sweep = remember { Animatable(0f) }
    var sweeping by remember { mutableStateOf(animate) }
    if (animate) {
        LaunchedEffect(Unit) {
            GaugeIntro.played = true
            val ease = { t: Float -> 1f - (1f - t) * (1f - t) * (1f - t) }
            sweep.animateTo(FaceGeometry.MAX_KMH, tween(900, easing = ease))
            sweep.animateTo(speedKmh, tween(900, easing = ease))
            sweeping = false
        }
    }
    return if (sweeping) sweep.value else speedKmh
}

@Composable
private fun CentreReadout(kmh: String, size: Dp, numberSize: Float, offsetY: Float, style: TextStyle, unitColor: Color) {
    val n = size.value * numberSize
    Column(Modifier.offset(y = (size.value * offsetY).dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Text(kmh, style = style.copy(fontSize = n.sp), modifier = Modifier.tightLine((n * 1.15f).dp).testTag("speed_gauge_value"))
        Text("km/h", style = Hub.type.caption.copy(fontSize = (size.value * 0.03f).sp, color = unitColor))
    }
}

/** Lux: digital speed in a small pill below the hub. */
@Composable
private fun LuxPill(kmh: String, size: Dp) {
    val s = size.value
    Column(Modifier.offset(y = (s * 0.17f).dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Box(
            Modifier.size(width = (s * 0.16f).dp, height = (s * 0.075f).dp).clip(CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            Canvas(Modifier.fillMaxSize()) {
                drawRoundRect(Color(0xFF0B0E12).copy(alpha = 0.85f), cornerRadius = CornerRadius(this.size.height / 2))
                drawRoundRect(Color.White.copy(alpha = 0.22f), cornerRadius = CornerRadius(this.size.height / 2), style = Stroke(1.dp.toPx()))
            }
            Text(kmh, style = TextStyle(fontSize = (s * 0.042f).sp, fontWeight = FontWeight.Light, color = Color.White),
                modifier = Modifier.tightLine((s * 0.05f).dp).testTag("speed_gauge_value"))
        }
        Text("km/h", style = TextStyle(fontSize = (s * 0.022f).sp, color = Color(0xFF9AA4AE)))
    }
}

private fun polar(r: Float, deg: Float, u: Float, c: Offset): Offset {
    val a = Math.toRadians(deg.toDouble())
    return Offset(c.x + r * u * sin(a).toFloat(), c.y - r * u * cos(a).toFloat())
}

/** drawArc wants degrees clockwise from 3 o'clock. */
private fun DrawScope.arc(color: Brush, r: Float, from: Float, to: Float, width: Float, u: Float, cap: StrokeCap = StrokeCap.Butt) {
    if (to <= from) return
    val rr = r * u
    drawArc(color, from - 90f, to - from, false, Offset(center.x - rr, center.y - rr), Size(rr * 2, rr * 2), style = Stroke(width * u, cap = cap))
}

private fun DrawScope.arc(color: Color, r: Float, from: Float, to: Float, width: Float, u: Float, cap: StrokeCap = StrokeCap.Butt) =
    arc(Brush.linearGradient(listOf(color, color)), r, from, to, width, u, cap)

private fun DrawScope.limitTick(limit: Int, span: Float, rIn: Float, rOut: Float, color: Color, u: Float) {
    val a = FaceGeometry.angle(limit.toFloat(), span)
    drawLine(color.copy(alpha = 0.35f), polar(rIn, a, u, center), polar(rOut, a, u, center), 12f * u, StrokeCap.Round)
    drawLine(color, polar(rIn, a, u, center), polar(rOut, a, u, center), 5f * u, StrokeCap.Round)
}

/** Race: the face's LED ring (r 342, w 64) is lit up to the speed; the rest is dimmed with an 80 % black arc. */
private fun DrawScope.race(kmh: Float, limit: Int, u: Float) {
    val span = FaceGeometry.RACE_SPAN
    val a = FaceGeometry.angle(kmh, span)
    arc(Color.Black.copy(alpha = 0.80f), 342f, a, span, 64f, u)
    // A little glow on the lit part so it reads as LEDs that are on.
    arc(Color(0xFF7CFF6B).copy(alpha = 0.10f), 342f, -span, a, 70f, u)
    limitTick(limit, span, 300f, 384f, Color.White, u)
}

/** Lux: amber glow trail (r 352), red-tipped needle, hub r 60. */
private fun DrawScope.lux(kmh: Float, limit: Int, u: Float) {
    val span = FaceGeometry.LUX_SPAN
    val a = FaceGeometry.angle(kmh, span)
    for (k in 4 downTo 1) arc(Color(0xFFFF9F1C).copy(alpha = 0.07f), 352f, -span, a, 10f + k * 9f, u)
    arc(Brush.sweepGradient(listOf(Color(0xFFFFB347), Color(0xFFFF7A00))), 352f, -span, a, 6f, u, StrokeCap.Round)
    limitTick(limit, span, 380f, 430f, Color(0xFFFF3B3B), u)
    // Needle: white body, red outer 37 %, shadow first.
    val tail = polar(-40f, a, u, center)
    val tip = polar(372f, a, u, center)
    val redFrom = polar(372f * 0.63f, a, u, center)
    drawLine(Color.Black.copy(alpha = 0.45f), tail + Offset(4f * u, 6f * u), tip + Offset(4f * u, 6f * u), 12f * u, StrokeCap.Round)
    drawLine(Color(0xFFF4F4F4), tail, redFrom, 9f * u, StrokeCap.Round)
    drawLine(Color(0xFFE02424), redFrom, tip, 7f * u, StrokeCap.Round)
    drawCircle(Brush.radialGradient(listOf(Color(0xFF4A4F57), Color(0xFF15181C)), center = center - Offset(15f * u, 15f * u), radius = 70f * u), 60f * u)
    drawCircle(Color.White.copy(alpha = 0.12f), 60f * u, style = Stroke(2f * u))
}

/** HUD: glowing cyan progress arc (r 392, ±119°). */
private fun DrawScope.hud(kmh: Float, limit: Int, u: Float) {
    val span = FaceGeometry.HUD_SPAN
    val a = FaceGeometry.angle(kmh, span)
    val cyan = Color(0xFF38D9F5)
    for (k in 5 downTo 1) arc(cyan.copy(alpha = 0.06f), 392f, -span, a, 8f + k * 10f, u)
    arc(Brush.sweepGradient(listOf(cyan, Color(0xFFB6F4FF), cyan)), 392f, -span, a, 8f, u, StrokeCap.Round)
    // Bright head at the current speed.
    val head = polar(392f, a, u, center)
    drawCircle(Color.White.copy(alpha = 0.25f), 18f * u, head)
    drawCircle(Color.White, 7f * u, head)
    limitTick(limit, span, 360f, 430f, Color(0xFFFF4D5E), u)
}
