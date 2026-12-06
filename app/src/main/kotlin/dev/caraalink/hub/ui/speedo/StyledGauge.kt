package dev.caraalink.hub.ui.speedo

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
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
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.caraalink.R
import dev.caraalink.hub.core.PrayerDay
import dev.caraalink.hub.core.PrayerName
import java.time.ZonedDateTime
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

/**
 * Night dimming of the photoreal faces (PLAN 8 #13): from Maghrib until Fajr the face is shown at
 * `hub_gauge_night_dim` brightness (0.4..1, default 0.75; 1 = never dim).
 */
object GaugeNight {
    const val PREF = "hub_gauge_night_dim"
    const val DEFAULT = 0.75f
    const val MIN = 0.4f

    fun clamp(v: Float): Float = (Math.round(v * 20f) / 20f).coerceIn(MIN, 1f)

    fun isNight(day: PrayerDay?, now: ZonedDateTime): Boolean {
        val times = day?.times ?: return false
        val fajr = times.firstOrNull { it.name == PrayerName.FAJR }?.at ?: return false
        val maghrib = times.firstOrNull { it.name == PrayerName.MAGHRIB }?.at ?: return false
        return !now.isBefore(maghrib) || now.isBefore(fajr)
    }

    fun brightness(day: PrayerDay?, now: ZonedDateTime, setting: Float): Float = if (isNight(day, now)) clamp(setting) else 1f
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
fun StyledSpeedGauge(
    style: SpeedoStyle, speedKmh: Float, limitKmh: Int, size: Dp, modifier: Modifier = Modifier, intro: Boolean = false,
    faceBrightness: Float = 1f,
) {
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
        // Decoded once per process (GaugeFaces), not on every open of the screen (PLAN §8 row 23).
        Image(rememberGaugeFace(face), null, Modifier.fillMaxSize().clip(CircleShape), contentScale = ContentScale.Crop)
        // HUD face sits at 50 % under its arc (PLAN 8 #13); every face also dims at night.
        val faceDim = 1f - faceBrightness.coerceIn(0.2f, 1f) * (if (style == SpeedoStyle.HUD) 0.5f else 1f)
        if (faceDim > 0f) Box(Modifier.fillMaxSize().clip(CircleShape).background(Color.Black.copy(alpha = faceDim)).testTag("speed_gauge_dim"))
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
            sweep.animateTo(FaceGeometry.MAX_KMH, tween(300, easing = ease))
            sweep.animateTo(speedKmh, tween(300, easing = ease))
            sweeping = false
        }
    }
    val glided = rememberGlidingSpeed(speedKmh) // PLAN §8 row 24
    return if (sweeping) sweep.value else glided
}

@Composable
private fun CentreReadout(kmh: String, size: Dp, numberSize: Float, offsetY: Float, style: TextStyle, unitColor: Color) {
    val n = size.value * numberSize
    Column(Modifier.offset(y = (size.value * offsetY).dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Text(kmh, style = style.copy(fontSize = n.sp), modifier = Modifier.tightLine((n * 1.15f).dp).testTag("speed_gauge_value"))
        Text("km/h", style = Hub.type.caption.copy(fontSize = (size.value * 0.03f).sp, color = unitColor))
    }
}

/** Lux: digital speed in a pill below the hub, 260×120 units, numerals 96 units (PLAN 8 #13). */
@Composable
private fun LuxPill(kmh: String, size: Dp) {
    val s = size.value / 1000f
    Column(Modifier.offset(y = (s * 190f).dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Box(Modifier.size(width = (s * 260f).dp, height = (s * 120f).dp), contentAlignment = Alignment.Center) {
            Canvas(Modifier.fillMaxSize()) {
                val cr = CornerRadius(this.size.height / 2)
                drawRoundRect(Color(0xFF07090C).copy(alpha = 0.9f), cornerRadius = cr)
                drawRoundRect(Color.White.copy(alpha = 0.22f), cornerRadius = cr, style = Stroke(1.5.dp.toPx()))
            }
            Text(kmh, style = TextStyle(fontSize = (s * 96f).sp, fontWeight = FontWeight.Normal, color = Color.White),
                modifier = Modifier.tightLine((s * 110f).dp).testTag("speed_gauge_value"))
        }
        Text("km/h", style = TextStyle(fontSize = (s * 26f).sp, color = Color(0xFF9AA4AE)))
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

private fun DrawScope.limitTick(limit: Int, span: Float, rIn: Float, rOut: Float, color: Color, u: Float, glow: Boolean = false) {
    val a = FaceGeometry.angle(limit.toFloat(), span)
    if (glow) for (k in 4 downTo 1) {
        drawLine(color.copy(alpha = 0.10f), polar(rIn, a, u, center), polar(rOut, a, u, center), (10f + k * 9f) * u, StrokeCap.Round)
    }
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
    limitTick(limit, span, 300f, 384f, Color(0xFFFF3B3B), u, glow = true)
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
    val tip = polar(340f, a, u, center)
    val redFrom = polar(340f * 0.63f, a, u, center)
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
    for (k in 6 downTo 1) arc(cyan.copy(alpha = 0.09f), 392f, -span, a, 10f + k * 11f, u, StrokeCap.Round)
    arc(cyan, 392f, -span, a, 16f, u, StrokeCap.Round)
    arc(Color.White, 392f, -span, a, 7f, u, StrokeCap.Round)
    // Bright head at the current speed.
    val head = polar(392f, a, u, center)
    drawCircle(Color.White.copy(alpha = 0.25f), 18f * u, head)
    drawCircle(Color.White, 7f * u, head)
    limitTick(limit, span, 360f, 430f, Color(0xFFFF4D5E), u)
}

/** Gauge face bitmaps, decoded once and kept for the process (PLAN §8 row 23: Speedo opens without a decode). */
object GaugeFaces {
    private val cache = java.util.concurrent.ConcurrentHashMap<Int, androidx.compose.ui.graphics.ImageBitmap>()
    val ids = intArrayOf(R.drawable.hub_gauge_race, R.drawable.hub_gauge_lux, R.drawable.hub_gauge_hud)

    fun get(ctx: android.content.Context, id: Int): androidx.compose.ui.graphics.ImageBitmap =
        cache.getOrPut(id) {
            val opts = android.graphics.BitmapFactory.Options().apply { inScaled = false }
            android.graphics.BitmapFactory.decodeResource(ctx.resources, id, opts).asImageBitmap().also { it.prepareToDraw() }
        }
}

/** Decodes the dial faces off the main thread so the first Speedo open is instant. Safe to call often. */
suspend fun warmGaugeFaces(ctx: android.content.Context) = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Default) {
    GaugeFaces.ids.forEach { id -> runCatching { GaugeFaces.get(ctx.applicationContext, id) } }
}

@Composable
private fun rememberGaugeFace(id: Int): androidx.compose.ui.graphics.painter.Painter {
    val ctx = androidx.compose.ui.platform.LocalContext.current
    val bitmap = remember(id) { GaugeFaces.get(ctx.applicationContext, id) }
    return remember(bitmap) { androidx.compose.ui.graphics.painter.BitmapPainter(bitmap) }
}
