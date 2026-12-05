package dev.caraalink.hub.ui.aa

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.caraalink.hub.ui.theme.Hub
import dev.caraalink.hub.ui.theme.localDigits
import kotlin.math.roundToInt

// The premium look around Android Auto: smoked glass, a lit top edge, soft coloured glow.

/** Smoked glass: dark translucent fill, light falling from the top, a hairline that is brighter at the top. */
fun Modifier.glass(shape: Shape, glow: Color? = null, elevation: Dp = 18.dp, tint: Color = Color(0xFF0B131C)): Modifier =
    this
        .shadow(elevation, shape, ambientColor = glow ?: Color.Black, spotColor = glow ?: Color.Black)
        .clip(shape)
        .background(Brush.verticalGradient(listOf(tint.copy(alpha = 0.90f), tint.copy(alpha = 0.97f))))
        .background(Brush.verticalGradient(0f to Color.White.copy(alpha = 0.10f), 0.45f to Color.White.copy(alpha = 0.02f), 1f to Color.Transparent))
        .border(1.dp, Brush.verticalGradient(listOf(Color.White.copy(alpha = 0.26f), Color.White.copy(alpha = 0.05f))), shape)

/** A sidebar card: glass with an optional accent wash in one corner. */
@Composable
fun GlassCard(
    modifier: Modifier = Modifier,
    accent: Color? = null,
    radius: Dp = 24.dp,
    content: @Composable BoxScope.() -> Unit,
) {
    val shape = RoundedCornerShape(radius)
    Box(
        modifier.glass(shape, elevation = 10.dp, tint = Color(0xFF111B25)).drawBehind {
            if (accent != null) {
                drawRect(Brush.radialGradient(listOf(accent.copy(alpha = 0.22f), Color.Transparent),
                    center = Offset(size.width, 0f), radius = size.maxDimension * 0.9f))
            }
        },
        content = content,
    )
}

/** 270-degree ring with the speed in the middle: theme gradient, red with a glow once over [limitKmh]. */
@Composable
fun SpeedRing(speedKmh: Float, limitKmh: Int, size: Dp, modifier: Modifier = Modifier, showUnit: Boolean = false, unit: String = "") {
    val c = Hub.colors
    val over = speedKmh > limitKmh
    val fraction = (speedKmh / 180f).coerceIn(0f, 1f)
    Box(modifier.size(size), contentAlignment = Alignment.Center) {
        Canvas(Modifier.fillMaxSize()) {
            val stroke = this.size.minDimension * 0.085f
            val inset = stroke / 2 + 1f
            val arc = Size(this.size.width - 2 * inset, this.size.height - 2 * inset)
            val tl = Offset(inset, inset)
            // Tick marks every 20 km/h.
            for (i in 0..9) {
                rotate(135f + 270f * i / 9f) {
                    drawLine(Color.White.copy(alpha = 0.18f), Offset(center.x + arc.width / 2 - stroke * 1.9f, center.y),
                        Offset(center.x + arc.width / 2 - stroke * 1.3f, center.y), strokeWidth = 1.2f, cap = StrokeCap.Round)
                }
            }
            drawArc(Color.White.copy(alpha = 0.08f), 135f, 270f, false, tl, arc, style = Stroke(stroke, cap = StrokeCap.Round))
            if (fraction > 0.003f) {
                val brush = if (over) Brush.sweepGradient(listOf(c.hot, c.hot)) else
                    Brush.sweepGradient(0f to c.accent1, 0.75f to c.accent2, 1f to c.accent1, center = center)
                rotate(135f) {
                    // Glow under the arc, then the arc.
                    drawArc(brush, 0f, 270f * fraction, false, tl, arc, alpha = 0.28f, style = Stroke(stroke * 2.2f, cap = StrokeCap.Round))
                    drawArc(brush, 0f, 270f * fraction, false, tl, arc, style = Stroke(stroke, cap = StrokeCap.Round))
                }
            }
        }
        androidx.compose.foundation.layout.Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(
                localDigits(speedKmh.roundToInt().toString()),
                style = Hub.type.display.copy(fontSize = (size.value * 0.34f).sp, fontWeight = FontWeight.ExtraBold),
                color = if (over) c.hot else c.textStrong,
            )
            if (showUnit) Text(unit, style = Hub.type.caption.copy(fontSize = (size.value * 0.085f).coerceAtLeast(11f).sp), color = c.muted)
        }
    }
}

/** Round road sign with the speed limit, as on Egyptian roads. */
@Composable
fun LimitSign(limitKmh: Int, size: Dp, modifier: Modifier = Modifier, alert: Boolean = false) {
    val red = Color(0xFFE5484D)
    Box(
        modifier.size(size).shadow(if (alert) 16.dp else 6.dp, androidx.compose.foundation.shape.CircleShape,
            ambientColor = red, spotColor = red)
            .clip(androidx.compose.foundation.shape.CircleShape).background(Color.White)
            .border(size * 0.11f, red, androidx.compose.foundation.shape.CircleShape),
        contentAlignment = Alignment.Center,
    ) {
        Text(localDigits(limitKmh.toString()), color = Color(0xFF111111),
            style = Hub.type.heading.copy(fontSize = (size.value * 0.36f).sp, fontWeight = FontWeight.ExtraBold))
    }
}
