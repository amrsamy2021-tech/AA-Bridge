package dev.caraalink.hub.ui.theme

import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import dev.caraalink.R

/**
 * Car-screen design tokens, taken from the prototype (https://claude.ai/artifact/GD4trKkyehLCY9jcL1BTYD).
 * Sizes are in the prototype's pixels: HubRoot scales the canvas so 1 dp = 1 prototype px on a 1280x720 screen.
 */
@Immutable
data class HubColors(
    val name: String,
    /** Accent one: "fine" state, gauge start, connected dot. */
    val accent1: Color,
    /** Accent two: Hijri date, pills, gauge middle. */
    val accent2: Color,
    /** The Android Auto tile and the Home buttons. */
    val aaTile: Color,
    val background: Color = Color(0xFF0A1118),
    val backgroundTop: Color = Color(0xFF123044),
    val backgroundBottom: Color = Color(0xFF070B10),
    val card: Color = Color.White.copy(alpha = 0.05f),
    val cardBorder: Color = Color.White.copy(alpha = 0.09f),
    val text: Color = Color(0xFFEAF2F7),
    val textStrong: Color = Color.White,
    val muted: Color = Color(0xFF8FA6B6),
    /** Labels under numbers (Cairo 600). */
    val label: Color = Color(0xFF7F95A8),
    val subtle: Color = Color(0xFF9FB3C2),
    val track: Color = Color.White.copy(alpha = 0.07f),
    val hot: Color = Color(0xFFE5484D),
    val warn: Color = Color(0xFFF5C451),
    val go: Color = Color(0xFF3DDC97),
    /** Night cockpit base gradient (PLAN §9) and the dark pool top-left; night and Ramadan change them. */
    val baseTop: Color = Color(0xFF060A0F),
    val baseBottom: Color = Color(0xFF020407),
    val poolTopLeft: Color = Color(0xFF0F1B27),
    /** Strength of the accent light pools, 1 = PLAN §9; lower at night so the screen glows less. */
    val poolStrength: Float = 1f,
) {
    /** The prototype's radial wash: lighter top-right, near black bottom-left. */
    val backgroundBrush: Brush
        get() = Brush.radialGradient(
            0f to backgroundTop, 0.55f to background, 1f to backgroundBottom,
            center = androidx.compose.ui.geometry.Offset(960f, -72f), radius = 1300f,
        )
}

object HubThemes {
    val Blue = HubColors("blue", accent1 = Color(0xFF3DDC97), accent2 = Color(0xFF5CC8FF), aaTile = Color(0xFF1C8C5A))
    val Green = HubColors("green", accent1 = Color(0xFFB8F34A), accent2 = Color(0xFF3DDC97), aaTile = Color(0xFFC2610C))
    val Purple = HubColors("purple", accent1 = Color(0xFFFF6BD6), accent2 = Color(0xFF9B7CFF), aaTile = Color(0xFF9B2C8C))

    /**
     * Ramadan (FEATURES-v3 F1): warm gold lantern light on a deep night base. Picked by the day cycle,
     * not by the `hub_theme` index, and only while `hub_ramadan_theme` is on.
     */
    val Ramadan = HubColors(
        "ramadan", accent1 = Color(0xFFF5C451), accent2 = Color(0xFFFFB547), aaTile = Color(0xFFB45309),
        baseTop = Color(0xFF0D0906), baseBottom = Color(0xFF030204), poolTopLeft = Color(0xFF2A1C0A),
    )

    /** Index as stored in the `hub_theme` setting: 0 blue, 1 green, 2 purple. */
    val all = listOf(Blue, Green, Purple)
    fun byIndex(i: Int): HubColors = all.getOrElse(i) { Blue }

    /** Colours of the five secondary Home tiles (trips, prayer, video, maintenance, fuel). */
    val TileTrips = Color(0xFF3B82F6)
    val TilePrayer = Color(0xFF14B8A6)
    val TileVideo = Color(0xFFF43F5E)
    val TileMaint = Color(0xFF8B5CF6)
    val TileFuel = Color(0xFFF59E0B)
}

val Cairo = FontFamily(
    Font(R.font.cairo_extralight, FontWeight.ExtraLight),
    Font(R.font.cairo_light, FontWeight.Light),
    Font(R.font.cairo_regular, FontWeight.Normal),
    Font(R.font.cairo_semibold, FontWeight.SemiBold),
    Font(R.font.cairo_bold, FontWeight.Bold),
    Font(R.font.cairo_extrabold, FontWeight.ExtraBold),
)

/** Shapes and spacing every car screen shares. */
object HubDimens {
    /** Glass panel corners (PLAN §9); secondary panels use [CardRadiusSmall], pills are fully round. */
    val CardRadius: Dp = 26.dp
    val CardRadiusSmall: Dp = 20.dp
    val ScreenPadding: Dp = 22.dp
    val Gap: Dp = 14.dp
    /** Smallest touch target on the car screen (PLAN 5.2). */
    val MinTouch: Dp = 64.dp
    /** Design canvas: at least this big on every car screen; wider or taller screens get more room. */
    val CanvasWidth: Dp = 1280.dp
    val CanvasHeight: Dp = 720.dp
}

/**
 * The night version of a theme (FEATURES-v3 F1): an even darker base and softer light pools, so the
 * screen glares less after Maghrib. Day is the theme itself, exactly as approved.
 */
fun HubColors.atNight(): HubColors = copy(
    baseTop = Color(0xFF030507), baseBottom = Color(0xFF000000),
    poolTopLeft = Color(0xFF09111A), poolStrength = 0.6f,
)

val LocalHubColors = staticCompositionLocalOf { HubThemes.Blue }

@Composable
fun HubTheme(themeIndex: Int = 0, colors: HubColors? = null, content: @Composable () -> Unit) {
    CompositionLocalProvider(
        LocalHubColors provides (colors ?: HubThemes.byIndex(themeIndex)),
        LocalHubType provides HubTypography(),
        content = content,
    )
}

object Hub {
    val colors: HubColors @Composable get() = LocalHubColors.current
    val type: HubTypography @Composable get() = LocalHubType.current
}
