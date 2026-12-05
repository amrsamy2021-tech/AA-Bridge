package dev.caraalink.hub.ui.aa

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag

/**
 * Stand-in for Android Auto's video in previews and screenshot tests: a night map (PLAN §9 map tokens) with a
 * glowing route and the car's position. On the car this area is AA's own picture.
 */
@Composable
fun FakeAaSurface(modifier: Modifier = Modifier) {
    Canvas(modifier.fillMaxSize().testTag("fake_aa_surface")) {
        val w = size.width
        val h = size.height
        drawRect(Color(0xFF0C131B))
        val road = Color(0xFF18232E)
        val minor = Color(0xFF131C26)
        for (i in 1..6) drawLine(minor, Offset(0f, h * i / 7f + h * 0.03f), Offset(w, h * i / 7f - h * 0.01f), strokeWidth = h * 0.008f)
        for (i in 1..4) drawLine(road, Offset(0f, h * i / 5f), Offset(w, h * i / 5f - h * 0.03f), strokeWidth = h * 0.022f)
        for (i in 1..4) drawLine(road, Offset(w * i / 5f - w * 0.02f, 0f), Offset(w * i / 5f + w * 0.015f, h), strokeWidth = w * 0.012f)
        val park = Color(0xFF0F2018)
        drawRoundRect(park, Offset(w * 0.27f, h * 0.25f), Size(w * 0.115f, h * 0.17f), CornerRadius(12f))
        drawRoundRect(park, Offset(w * 0.74f, h * 0.56f), Size(w * 0.155f, h * 0.12f), CornerRadius(12f))
        val route = Path().apply {
            moveTo(w * 0.19f, h * 1.02f)
            lineTo(w * 0.21f, h * 0.74f)
            cubicTo(w * 0.23f, h * 0.55f, w * 0.33f, h * 0.53f, w * 0.41f, h * 0.505f)
            lineTo(w * 0.55f, h * 0.53f)
            lineTo(w * 0.67f, h * 0.47f)
        }
        val blue = Color(0xFF6EC3FF)
        // Glow: wide soft strokes under the crisp one.
        for ((width, alpha) in listOf(0.075f to 0.06f, 0.05f to 0.10f, 0.032f to 0.18f)) {
            drawPath(route, blue.copy(alpha = alpha), style = Stroke(h * width, cap = StrokeCap.Round, join = StrokeJoin.Round))
        }
        drawPath(route, blue, style = Stroke(h * 0.014f, cap = StrokeCap.Round, join = StrokeJoin.Round))
        val me = Offset(w * 0.21f, h * 0.78f)
        drawCircle(blue.copy(alpha = 0.18f), h * 0.05f, me)
        drawCircle(Color.White, h * 0.024f, me)
        drawCircle(Color(0xFF3B9BFF), h * 0.015f, me)
        // Edge vignette.
        drawRect(Brush.radialGradient(0.55f to Color.Transparent, 1f to Color.Black.copy(alpha = 0.55f),
            center = Offset(w / 2, h / 2), radius = maxOf(w, h) * 0.75f))
    }
}
