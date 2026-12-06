package dev.caraalink.hub.ui.trips

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.size
import androidx.compose.ui.platform.testTag
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.ExperimentalTextApi
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.caraalink.hub.ui.theme.BackButton
import dev.caraalink.hub.ui.theme.Hub
import dev.caraalink.hub.ui.theme.numerals
import dev.caraalink.hub.ui.theme.tightLine

/** Shared bits of the WS4 screens in the PLAN §9 "Night cockpit" style. */
object Ws4 {
    val MapBase = Color(0xFF0C131B)
    val MapRoad = Color(0xFF18232E)
    val MapPark = Color(0xFF0F1F17)
}

/** Title (and an optional line under it) on the reading side, back card on the far side. */
@Composable
fun ScreenHeader(title: String?, onBack: (() -> Unit)?, subtitle: String? = null, trailing: @Composable () -> Unit = {}) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        if (title != null) {
            Column(Modifier.weight(1f)) {
                Text(title, style = Hub.type.title, color = Hub.colors.textStrong)
                if (subtitle != null) Text(subtitle, style = Hub.type.caption, color = Hub.colors.label)
            }
        } else Spacer(Modifier.weight(1f))
        trailing()
        if (onBack != null) {
            Spacer(Modifier.width(18.dp))
            BackButton(onBack)
        }
    }
}

/** A big value in Light gradient numerals with its unit beside it (unit on the reading-end side). */
@OptIn(ExperimentalTextApi::class)
@Composable
fun BigValue(value: String, unit: String?, size: Int = 44, hot: Boolean = false, color: Color? = null, modifier: Modifier = Modifier) {
    Row(modifier, verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        val base: TextStyle = Hub.type.number.copy(fontSize = size.sp, lineHeight = (size * 1.1f).sp)
        Text(
            value, style = if (color != null) base.copy(brush = Brush.verticalGradient(listOf(color, color.copy(alpha = 0.7f)))) else base.numerals(hot),
            // Cairo's line box is ~1.9 em; report a tight box so the label under the number stays inside its card.
            modifier = Modifier.tightLine((size * 1.1f).dp),
        )
        if (unit != null) Text(unit, style = Hub.type.caption, color = Hub.colors.label, modifier = Modifier.padding(bottom = 6.dp))
    }
}

/** Dark street map: base colour, a few slanted roads, optional park blocks. Fills the draw scope. */
fun DrawScope.darkStreets(parks: Boolean = false) {
    drawRect(Ws4.MapBase)
    val w = size.width
    val h = size.height
    if (parks) {
        drawRoundRect(Ws4.MapPark, Offset(w * 0.27f, h * 0.25f), Size(w * 0.12f, h * 0.17f), androidx.compose.ui.geometry.CornerRadius(14f))
        drawRoundRect(Ws4.MapPark, Offset(w * 0.73f, h * 0.56f), Size(w * 0.16f, h * 0.12f), androidx.compose.ui.geometry.CornerRadius(14f))
    }
    val road = 14.dp.toPx()
    listOf(0.29f to 0.2f, 0.65f to 0.06f, 0.88f to -0.03f).forEach { (x, skew) ->
        drawLine(Ws4.MapRoad, Offset(w * x, 0f), Offset(w * (x - skew * 0.5f) + w * skew * 0.2f, h), road)
    }
    listOf(0.2f to -0.06f, 0.48f to 0.03f, 0.78f to -0.05f).forEach { (y, tilt) ->
        drawLine(Ws4.MapRoad, Offset(0f, h * (y - tilt)), Offset(w, h * (y + tilt)), road)
    }
}

/**
 * A glowing route: wide soft strokes under a crisp one, gradient from [from] (start) to [to] (end),
 * hollow rings at both ends.
 */
fun DrawScope.glowRoute(xy: List<Pair<Float, Float>>, from: Color, to: Color, width: Float = 10f) {
    if (xy.size < 2) return
    val path = Path().apply {
        moveTo(xy[0].first, xy[0].second)
        // Smooth the polyline with quadratic curves through midpoints.
        for (k in 1 until xy.size) {
            val (px, py) = xy[k - 1]
            val (x, y) = xy[k]
            if (k == 1) lineTo((px + x) / 2, (py + y) / 2) else quadraticBezierTo(px, py, (px + x) / 2, (py + y) / 2)
        }
        lineTo(xy.last().first, xy.last().second)
    }
    val s = Offset(xy.first().first, xy.first().second)
    val e = Offset(xy.last().first, xy.last().second)
    val brush = Brush.linearGradient(listOf(from, to), s, e)
    val w = width * density // dp to px
    listOf(3.2f to 0.07f, 2.4f to 0.12f, 1.7f to 0.2f).forEach { (k, a) ->
        drawPath(path, brush, alpha = a, style = Stroke(w * k, cap = StrokeCap.Round, join = StrokeJoin.Round))
    }
    drawPath(path, brush, style = Stroke(w * 0.8f, cap = StrokeCap.Round, join = StrokeJoin.Round))
    listOf(s to from, e to to).forEach { (o, c) ->
        drawCircle(c.copy(alpha = 0.25f), w * 1.9f, o)
        drawCircle(Ws4.MapBase, w * 1.2f, o)
        drawCircle(c, w * 1.2f, o, style = Stroke(w * 0.5f))
    }
}

/**
 * Clay art on a soft rounded tile (PLAN §8 rows 17-19): [bg] fills the tile, the clay bitmap `hub_ic_<name>` sits
 * centred at [art] size. Falls back to the line [fallback] icon if the bitmap is missing.
 */
@Composable
fun ClayTile(
    name: String,
    fallback: androidx.compose.ui.graphics.vector.ImageVector,
    bg: Color,
    modifier: Modifier = Modifier,
    size: androidx.compose.ui.unit.Dp = 54.dp,
    radius: androidx.compose.ui.unit.Dp = 16.dp,
    art: androidx.compose.ui.unit.Dp = size * 0.74f,
) {
    val ctx = androidx.compose.ui.platform.LocalContext.current
    val res = androidx.compose.runtime.remember(name) { dev.caraalink.hub.ui.theme.clayRes(ctx, name) }
    androidx.compose.foundation.layout.Box(
        modifier.size(size)
            .background(bg, androidx.compose.foundation.shape.RoundedCornerShape(radius))
            .border(1.dp, Color.White.copy(alpha = 0.06f), androidx.compose.foundation.shape.RoundedCornerShape(radius))
            .testTag("clay_$name"),
        contentAlignment = Alignment.Center,
    ) {
        if (res != 0) androidx.compose.foundation.Image(androidx.compose.ui.res.painterResource(res), null, Modifier.size(art))
        else dev.caraalink.hub.ui.theme.HubIcon(fallback, tint = Color.White, size = minOf(art, 26.dp))
    }
}
