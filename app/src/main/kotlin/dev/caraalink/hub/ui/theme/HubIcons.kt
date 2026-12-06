package dev.caraalink.hub.ui.theme

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.addPathNodes
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * The car screen's one line-icon set (PLAN §9): 24 grid, stroke 1.8, round caps and joins, no fill.
 * No emoji anywhere on the car screen: use these, tinted, inside [HubChip] or [HubIcon].
 */
object HubIcons {
    val Route = icon("route", "M8 6h7.5a3.5 3.5 0 0 1 0 7h-7a3.5 3.5 0 0 0 0 7H16", "M6 8a2 2 0 1 0 0-4 2 2 0 0 0 0 4Z", "M18 22a2 2 0 1 0 0-4 2 2 0 0 0 0 4Z")
    val Mosque = icon("mosque", "M3 21h18", "M6 21v-8h12v8", "M12 4c-3 1.8-5 4.2-5 7h10c0-2.8-2-5.2-5-7Z", "M12 2v2", "M10 21v-3a2 2 0 0 1 4 0v3", "M20 21V9", "M20 9l-1-2h2Z")
    val Play = icon("play", "M3 7a3 3 0 0 1 3-3h12a3 3 0 0 1 3 3v10a3 3 0 0 1-3 3H6a3 3 0 0 1-3-3Z", "M10 9l5 3-5 3Z")
    val Wrench = icon("wrench", "M14.7 6.3a4 4 0 0 0-5.2 5.2L4 17v3h3l5.5-5.5a4 4 0 0 0 5.2-5.2l-2.6 2.6-2.2-.6-.6-2.2Z")
    val Fuel = icon("fuel", "M4 21V5a2 2 0 0 1 2-2h6a2 2 0 0 1 2 2v16", "M3 21h12", "M4 10h10", "M14 8l3 3v6a1.5 1.5 0 0 0 3 0V8l-3-3")
    val Aa = icon("aa", "M12 3l7 18-7-4-7 4Z")
    val Bell = icon("bell", "M6 16v-5a6 6 0 0 1 12 0v5l2 2H4Z", "M10 20a2 2 0 0 0 4 0")
    val Lock = icon("lock", "M6 11h12v9H6Z", "M8 11V8a4 4 0 0 1 8 0v3")
    val Pin = icon("pin", "M12 21s-6-5.5-6-11a6 6 0 0 1 12 0c0 5.5-6 11-6 11Z", "M12 12a2 2 0 1 0 0-4 2 2 0 0 0 0 4Z")
    val Home = icon("home", "M4 11l8-7 8 7", "M6 9.5V20h12V9.5", "M10 20v-5h4v5")
    val Gauge = icon("gauge", "M4 16a8 8 0 1 1 16 0", "M12 16l4-5", "M8 20h8")
    val Flag = icon("flag", "M5 21V4", "M5 4h11l-2 4 2 4H5")
    val Timer = icon("timer", "M12 21a8 8 0 1 0 0-16 8 8 0 0 0 0 16Z", "M12 9v4l2.5 2", "M9 2h6")
    val Music = icon("music", "M9 18V5l11-2v13", "M9 18a3 3 0 1 1-6 0 3 3 0 0 1 6 0Z", "M20 16a3 3 0 1 1-6 0 3 3 0 0 1 6 0Z")
    val Pause = icon("pause", "M8 5v14", "M16 5v14")
    val Triangle = icon("triangle", "M8 5l11 7-11 7Z")
    val Stop = icon("stop", "M7 7h10v10H7Z")
    val Next = icon("next", "M6 5l9 7-9 7Z", "M18 5v14")
    val Turn = icon("turn", "M6 20v-7a4 4 0 0 1 4-4h9", "M15 5l4 4-4 4", mirror = true)
    val Cloud = icon("cloud", "M7 18h10a4 4 0 0 0 .5-8 6 6 0 0 0-11.5 1.5A3.3 3.3 0 0 0 7 18Z")
    val Sun = icon("sun", "M12 16a4 4 0 1 0 0-8 4 4 0 0 0 0 8Z", "M12 2v2", "M12 20v2", "M4.9 4.9l1.4 1.4", "M17.7 17.7l1.4 1.4", "M2 12h2", "M20 12h2", "M4.9 19.1l1.4-1.4", "M17.7 6.3l1.4-1.4")
    val PartlyCloudy = icon("partly_cloudy", "M15 9a3 3 0 1 0-5.6-1.5", "M12 2v1.5", "M6.3 4.3l1 1", "M17.7 4.3l-1 1", "M19.5 9H18", "M7 20h9a3.5 3.5 0 0 0 .4-7 5 5 0 0 0-9.6 1.2A2.9 2.9 0 0 0 7 20Z")
    val Rain = icon("rain", "M7 15h10a4 4 0 0 0 .5-8 6 6 0 0 0-11.5 1.5A3.3 3.3 0 0 0 7 15Z", "M8 18l-1 3", "M12 18l-1 3", "M16 18l-1 3")
    val Link = icon("link", "M10 14a4 4 0 0 0 5.7 0l3-3a4 4 0 0 0-5.7-5.7l-1 1", "M14 10a4 4 0 0 0-5.7 0l-3 3a4 4 0 0 0 5.7 5.7l1-1")
    val Cal = icon("cal", "M4 7a2 2 0 0 1 2-2h12a2 2 0 0 1 2 2v12a2 2 0 0 1-2 2H6a2 2 0 0 1-2-2Z", "M4 10h16", "M8 3v4", "M16 3v4")
    val Back = icon("back", "M15 5l-7 7 7 7", mirror = true)
    val Kaaba = icon("kaaba", "M5 8l7-3 7 3v9l-7 3-7-3Z", "M5 8l7 3 7-3", "M12 11v9", "M5 11.5l7 3 7-3")
    // Line fallbacks for art that only ships as clay bitmaps (hub_ic_<name>.png).
    val Car = icon("car", "M3 16v-3l2-5h14l2 5v3Z", "M3 13h18", "M7 19a2 2 0 1 0 0-4 2 2 0 0 0 0 4Z", "M17 19a2 2 0 1 0 0-4 2 2 0 0 0 0 4Z")
    val Settings = icon("settings", "M12 15a3 3 0 1 0 0-6 3 3 0 0 0 0 6Z", "M12 2v3", "M12 19v3", "M2 12h3", "M19 12h3", "M4.9 4.9l2.1 2.1", "M17 17l2.1 2.1", "M4.9 19.1L7 17", "M17 7l2.1-2.1")
    val Oil = icon("oil", "M12 3s-6 7-6 11a6 6 0 0 0 12 0c0-4-6-11-6-11Z")
    val Phone = icon("phone", "M7 3h10a1 1 0 0 1 1 1v16a1 1 0 0 1-1 1H7a1 1 0 0 1-1-1V4a1 1 0 0 1 1-1Z", "M11 18h2")
    val Moon = icon("moon", "M20 14.5A8 8 0 0 1 9.5 4a8 8 0 1 0 10.5 10.5Z")
    val Battery = icon("battery", "M3 8a2 2 0 0 1 2-2h12a2 2 0 0 1 2 2v8a2 2 0 0 1-2 2H5a2 2 0 0 1-2-2Z", "M22 11v2")

    private fun icon(name: String, vararg paths: String, mirror: Boolean = false): ImageVector =
        ImageVector.Builder("hub_$name", 24.dp, 24.dp, 24f, 24f, autoMirror = mirror).apply {
            for (d in paths) {
                addPath(
                    pathData = addPathNodes(d),
                    fill = null,
                    stroke = SolidColor(Color.White),
                    strokeLineWidth = 1.8f,
                    strokeLineCap = StrokeCap.Round,
                    strokeLineJoin = StrokeJoin.Round,
                )
            }
        }.build()
}

/**
 * One icon at [size]. From [CLAY_MIN] up, Amr's clay 3D art (`res/drawable-nodpi/hub_ic_<name>.png`, PLAN §8
 * row 15) is drawn when it exists, untinted; smaller sizes and icons without art keep the tinted line icon.
 * Decorative by default: give the parent its spoken label.
 */
@Composable
fun HubIcon(icon: ImageVector, modifier: Modifier = Modifier, tint: Color = Hub.colors.text, size: Dp = 24.dp) {
    val art = if (size >= CLAY_MIN) clayRes(icon) else 0
    if (art != 0) Image(painterResource(art), null, modifier.size(size))
    else Icon(icon, contentDescription = null, modifier = modifier.size(size), tint = tint)
}

/** Icons this size or larger use the clay bitmaps (PLAN §8 row 15); small controls keep line icons. */
val CLAY_MIN: Dp = 28.dp

/** Line icons whose clay art has another name (the dock glyphs). */
private val CLAY_ALIAS = mapOf("route" to "trips", "mosque" to "prayer", "wrench" to "maint")

/** `hub_ic_<name>` for [icon], or 0 when no clay art ships for it. */
@Composable
fun clayRes(icon: ImageVector): Int {
    val ctx = LocalContext.current
    val name = icon.name.removePrefix("hub_")
    return remember(name) { clayRes(ctx, CLAY_ALIAS[name] ?: name) }
}

@android.annotation.SuppressLint("DiscouragedApi")
fun clayRes(ctx: android.content.Context, name: String): Int =
    ctx.resources.getIdentifier("hub_ic_$name", "drawable", ctx.packageName)
