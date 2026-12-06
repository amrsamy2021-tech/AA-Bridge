package dev.caraalink.hub.ui.voice

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.addPathNodes
import androidx.compose.ui.unit.dp

/** WS8 line icons in the Hub's style (24 grid, stroke 1.8, round caps; tint with HubIcon). */
object VoiceIcons {
    val Mic = icon("mic", "M12 3a3 3 0 0 1 3 3v6a3 3 0 0 1-6 0V6a3 3 0 0 1 3-3Z", "M5 11a7 7 0 0 0 14 0", "M12 18v3", "M8 21h8")
    val Chat = icon("chat", "M4 5h16v11H9l-5 4Z", "M8 9h8", "M8 12h5")
    val Shield = icon("shield", "M12 3l8 3v6c0 4.5-3.4 8.2-8 9-4.6-.8-8-4.5-8-9V6Z", "M9 12l2 2 4-4")
    val Speaker = icon("speaker", "M4 9h4l5-4v14l-5-4H4Z", "M16 9a4 4 0 0 1 0 6", "M18.5 6.5a7.5 7.5 0 0 1 0 11")
    val Check = icon("check", "M5 12.5l4.5 4.5L19 7.5")
    val CallMissed = icon("call_missed", "M5 4h3l2 5-2.5 1.5a11 11 0 0 0 6 6L15 14l5 2v3a2 2 0 0 1-2 2A16 16 0 0 1 3 6a2 2 0 0 1 2-2Z", "M15 3l6 6", "M21 3l-6 6")
    val Backspace = icon("backspace", "M9 5h11v14H9l-6-7Z", "M12 9l5 6", "M17 9l-5 6", mirror = true)

    private fun icon(name: String, vararg paths: String, mirror: Boolean = false): ImageVector =
        ImageVector.Builder("hub_$name", 24.dp, 24.dp, 24f, 24f, autoMirror = mirror).apply {
            for (d in paths) {
                addPath(
                    pathData = addPathNodes(d), fill = null, stroke = SolidColor(Color.White), strokeLineWidth = 1.8f,
                    strokeLineCap = StrokeCap.Round, strokeLineJoin = StrokeJoin.Round,
                )
            }
        }.build()
}
