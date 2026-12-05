package dev.caraalink.hub.ui.aa

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.unit.Dp

/** Drawn icons for the car screen (no emoji: they render differently on every phone). */
enum class AaIcon { HOME, PLAY, PAUSE, NEXT, PREVIOUS, MOSQUE, TURN_RIGHT, TURN_LEFT, STRAIGHT, U_TURN, NOTE }

@Composable
fun AaGlyph(icon: AaIcon, color: Color, size: Dp, modifier: Modifier = Modifier) {
    Canvas(modifier.size(size)) {
        // Every icon is drawn on a 24x24 grid.
        scale(this.size.minDimension / 24f, pivot = Offset.Zero) { draw(icon, color) }
    }
}

private fun DrawScope.draw(icon: AaIcon, c: Color) {
    val line = Stroke(2.2f, cap = StrokeCap.Round, join = StrokeJoin.Round)
    val bold = Stroke(3f, cap = StrokeCap.Round, join = StrokeJoin.Round)
    when (icon) {
        AaIcon.HOME -> {
            drawPath(Path().apply {
                moveTo(3.5f, 11f); lineTo(12f, 4f); lineTo(20.5f, 11f)
            }, c, style = line)
            drawPath(Path().apply {
                moveTo(6f, 9.5f); lineTo(6f, 19.5f); lineTo(10f, 19.5f); lineTo(10f, 14.5f)
                lineTo(14f, 14.5f); lineTo(14f, 19.5f); lineTo(18f, 19.5f); lineTo(18f, 9.5f)
            }, c, style = line)
        }
        AaIcon.PLAY -> drawPath(Path().apply { moveTo(7f, 4.5f); lineTo(19.5f, 12f); lineTo(7f, 19.5f); close() }, c)
        AaIcon.PAUSE -> {
            drawRoundRect(c, Offset(6f, 4.5f), Size(4f, 15f), CornerRadius(1.2f))
            drawRoundRect(c, Offset(14f, 4.5f), Size(4f, 15f), CornerRadius(1.2f))
        }
        AaIcon.NEXT -> {
            drawPath(Path().apply { moveTo(5f, 5f); lineTo(15f, 12f); lineTo(5f, 19f); close() }, c)
            drawRoundRect(c, Offset(16.5f, 5f), Size(2.8f, 14f), CornerRadius(1f))
        }
        AaIcon.PREVIOUS -> {
            drawPath(Path().apply { moveTo(19f, 5f); lineTo(9f, 12f); lineTo(19f, 19f); close() }, c)
            drawRoundRect(c, Offset(4.7f, 5f), Size(2.8f, 14f), CornerRadius(1f))
        }
        AaIcon.MOSQUE -> {
            // Dome with a crescent tip, the hall under it, and a minaret.
            drawPath(Path().apply {
                moveTo(5f, 20f); lineTo(5f, 13.5f)
                cubicTo(5f, 9.5f, 8.5f, 8f, 11f, 6.2f)
                cubicTo(13.5f, 8f, 17f, 9.5f, 17f, 13.5f)
                lineTo(17f, 20f); close()
            }, c)
            drawLine(c, Offset(11f, 6.2f), Offset(11f, 3.6f), strokeWidth = 1.4f, cap = StrokeCap.Round)
            drawRoundRect(c, Offset(18.6f, 7.5f), Size(2.6f, 12.5f), CornerRadius(0.8f))
            drawPath(Path().apply { moveTo(18.4f, 7.6f); lineTo(19.9f, 4.6f); lineTo(21.4f, 7.6f); close() }, c)
            drawRoundRect(Color.Black.copy(alpha = 0.35f), Offset(9.6f, 15f), Size(2.8f, 5f), CornerRadius(1.4f))
            drawLine(c, Offset(3f, 20.5f), Offset(22f, 20.5f), strokeWidth = 1.4f, cap = StrokeCap.Round)
        }
        AaIcon.TURN_RIGHT -> {
            drawPath(Path().apply { moveTo(7f, 21f); lineTo(7f, 13f); cubicTo(7f, 10f, 9f, 9f, 11f, 9f); lineTo(17f, 9f) }, c, style = bold)
            drawPath(Path().apply { moveTo(13.5f, 4.5f); lineTo(19f, 9f); lineTo(13.5f, 13.5f) }, c, style = bold)
        }
        AaIcon.TURN_LEFT -> {
            drawPath(Path().apply { moveTo(17f, 21f); lineTo(17f, 13f); cubicTo(17f, 10f, 15f, 9f, 13f, 9f); lineTo(7f, 9f) }, c, style = bold)
            drawPath(Path().apply { moveTo(10.5f, 4.5f); lineTo(5f, 9f); lineTo(10.5f, 13.5f) }, c, style = bold)
        }
        AaIcon.STRAIGHT -> {
            drawLine(c, Offset(12f, 21f), Offset(12f, 5f), strokeWidth = 3f, cap = StrokeCap.Round)
            drawPath(Path().apply { moveTo(7f, 9.5f); lineTo(12f, 4f); lineTo(17f, 9.5f) }, c, style = bold)
        }
        AaIcon.U_TURN -> {
            drawPath(Path().apply { moveTo(16f, 21f); lineTo(16f, 10f); cubicTo(16f, 3f, 7f, 3f, 7f, 10f); lineTo(7f, 15f) }, c, style = bold)
            drawPath(Path().apply { moveTo(3f, 11.5f); lineTo(7f, 16f); lineTo(11f, 11.5f) }, c, style = bold)
        }
        AaIcon.NOTE -> {
            drawCircle(c, 3.2f, Offset(8f, 17.5f))
            drawCircle(c, 3.2f, Offset(17f, 15.5f))
            drawPath(Path().apply { moveTo(10.6f, 17.5f); lineTo(10.6f, 6.5f); lineTo(19.6f, 4.5f); lineTo(19.6f, 15.5f) }, c, style = line)
        }
    }
}

/** The icon for a Maps instruction when Maps sent no picture. */
internal fun turnIcon(instruction: String): AaIcon {
    val i = instruction.lowercase()
    return when {
        "u-turn" in i || "دوران" in i || "ارجع" in i -> AaIcon.U_TURN
        "left" in i || "يسار" in i -> AaIcon.TURN_LEFT
        "right" in i || "يمين" in i -> AaIcon.TURN_RIGHT
        else -> AaIcon.STRAIGHT
    }
}
