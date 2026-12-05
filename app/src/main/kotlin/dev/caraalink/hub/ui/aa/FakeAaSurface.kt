package dev.caraalink.hub.ui.aa

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag

/** A night-mode map with a route, standing in for Android Auto's video in previews and screenshot tests. */
@Composable
fun FakeAaSurface(modifier: Modifier = Modifier) {
    Canvas(modifier.fillMaxSize().testTag("fake_aa_surface")) {
        val w = size.width
        val h = size.height
        drawRect(Color(0xFF1F2A36))
        val road = Color(0xFF34465A)
        for (i in 1..4) drawLine(road, Offset(0f, h * i / 5f), Offset(w, h * i / 5f - h * 0.02f), strokeWidth = h * 0.02f)
        for (i in 1..4) drawLine(road, Offset(w * i / 5f, 0f), Offset(w * i / 5f + w * 0.01f, h), strokeWidth = w * 0.012f)
        val park = Color(0xFF1E3B2C)
        drawRoundRect(park, Offset(w * 0.25f, h * 0.27f), Size(w * 0.12f, h * 0.16f), CornerRadius(8f))
        drawRoundRect(park, Offset(w * 0.75f, h * 0.55f), Size(w * 0.14f, h * 0.12f), CornerRadius(8f))
        val route = Path().apply {
            moveTo(w * 0.22f, h)
            lineTo(w * 0.235f, h * 0.78f)
            cubicTo(w * 0.25f, h * 0.55f, w * 0.38f, h * 0.5f, w * 0.48f, h * 0.48f)
            lineTo(w * 0.6f, h * 0.5f)
            lineTo(w * 0.72f, h * 0.44f)
        }
        drawPath(route, Color(0xFF4EA4F5), style = Stroke(h * 0.016f, cap = StrokeCap.Round))
        drawCircle(Color.White, h * 0.026f, Offset(w * 0.235f, h * 0.78f))
        drawCircle(Color(0xFF4EA4F5), h * 0.017f, Offset(w * 0.235f, h * 0.78f))
    }
}
