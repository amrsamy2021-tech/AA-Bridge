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
    /** True for the daylight look: dark ink on a light screen. */
    val isLight: Boolean = false,
    /**
     * The ink of hairlines, tracks, grid dots and faint fills, always used with an alpha
     * (`c.ink.copy(alpha = 0.07f)`): white on the dark looks, deep slate on the daylight look.
     */
    val ink: Color = Color.White,
    /** Body of knobs and handles (equalizer); its pointer is [textStrong]. */
    val control: Color = Color(0xFF121B24),
    /** Glass panels, pills and the frosted bar over Android Auto. */
    val glass: HubGlassStyle = HubGlassStyle.Dark,
    /** Fill of every big number (PLAN §9), and the over-limit fill. */
    val numeral: Brush = NumeralDark,
    val numeralHot: Brush = NumeralHotDark,
    /** The drawn maps (trip route, travel). */
    val map: HubMapColors = HubMapColors.Dark,
    /** This theme's dark look, for instrument dials and anything drawn over a photo or video; null = this. */
    val darkTwin: HubColors? = null,
) {
    /** The prototype's radial wash: lighter top-right, near black bottom-left. */
    val backgroundBrush: Brush
        get() = Brush.radialGradient(
            0f to backgroundTop, 0.55f to background, 1f to backgroundBottom,
            center = androidx.compose.ui.geometry.Offset(960f, -72f), radius = 1300f,
        )

    /** The dark look of this theme (itself when it already is one). */
    val dark: HubColors get() = darkTwin ?: this
}

/** White to #A9BCCB, top to bottom (PLAN §9). */
private val NumeralDark: Brush = Brush.verticalGradient(listOf(Color.White, Color(0xFFA9BCCB)))

/** Over the speed limit: #FFB3B5 to #FF5A5F. */
private val NumeralHotDark: Brush = Brush.verticalGradient(listOf(Color(0xFFFFB3B5), Color(0xFFFF5A5F)))

/**
 * How glass is built (see [glass], [Pill] and the bar over Android Auto). The dark values are PLAN §9's
 * night-cockpit glass; [Daylight] is frosted white with soft slate shadows, so panels lift off a light screen.
 */
@Immutable
data class HubGlassStyle(
    /** The deep drop shadow and the tight contact shadow under a panel. */
    val shadowDeep: Color,
    val shadowContact: Color,
    /** The solid base under the fill; keeps panels readable over photos. */
    val base: Color,
    /** Fill gradient, top / 55 % / bottom. */
    val fillTop: Color,
    val fillMid: Color,
    val fillBottom: Color,
    /** The 1 px rim, a diagonal gradient from top start to bottom end (0, 35, 70, 100 %). */
    val rim: List<Color>,
    /** The inner highlight along the top edge. */
    val highlight: Color,
    /** Pill and capsule base, under the accent tint. */
    val pill: Color,
    /** The frosted bar over Android Auto: base, shadow, ring, and the sheen at its top. */
    val bar: Color,
    val barShadow: Color,
    val barRing: Color,
    val sheen: Color,
    /** Scales every coloured glow (hot panels, pills, buttons, chips): soft halos on a light screen read as smudges. */
    val glowStrength: Float = 1f,
    /** How far a glossy button's far corner falls toward black; a lighter fall keeps colours clean on white. */
    val buttonShade: Float = 0.60f,
) {
    companion object {
        val Dark = HubGlassStyle(
            shadowDeep = Color.Black.copy(alpha = 0.85f),
            shadowContact = Color.Black.copy(alpha = 0.40f),
            base = Color(0xFF0A1016).copy(alpha = 0.55f),
            fillTop = Color.White.copy(alpha = 0.07f),
            fillMid = Color.White.copy(alpha = 0.018f),
            fillBottom = Color.White.copy(alpha = 0.03f),
            rim = listOf(Color.White.copy(alpha = 0.26f), Color.White.copy(alpha = 0.05f), Color.White.copy(alpha = 0.02f), Color.White.copy(alpha = 0.10f)),
            highlight = Color.White.copy(alpha = 0.10f),
            pill = Color(0xFF071017).copy(alpha = 0.8f),
            bar = Color(0xFF080C12).copy(alpha = 0.78f),
            barShadow = Color.Black.copy(alpha = 0.7f),
            barRing = Color.White.copy(alpha = 0.08f),
            sheen = Color.White,
        )
    }
}

/** Colours of the maps the Hub draws itself (trip route, travel); Android Auto's map is its own. */
@Immutable
data class HubMapColors(val base: Color, val road: Color, val park: Color, /** Edge vignette over the map. */ val vignette: Color) {
    companion object {
        val Dark = HubMapColors(
            base = Color(0xFF0C131B), road = Color(0xFF18232E), park = Color(0xFF0F1F17), vignette = Color.Black.copy(alpha = 0.55f),
        )
    }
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

    /** The daylight looks (light day theme): same hues, deepened for contrast on white in the sun. */
    private val Daylight: Map<HubColors, HubColors> = mapOf(
        Blue to Blue.inDaylight(accent1 = Color(0xFF0A9367), accent2 = Color(0xFF0B76BC)),
        Green to Green.inDaylight(accent1 = Color(0xFF4D8A05), accent2 = Color(0xFF0A9367)),
        Purple to Purple.inDaylight(accent1 = Color(0xFFC0309A), accent2 = Color(0xFF6644DA)),
        Ramadan to Ramadan.inDaylight(accent1 = Color(0xFFB06F0E), accent2 = Color(0xFFC25E06)),
    )

    /** [theme]'s daylight look; a theme without its own tuned accents keeps its accents. */
    fun daylight(theme: HubColors): HubColors = Daylight[theme] ?: theme.inDaylight(theme.accent1, theme.accent2)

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

/**
 * Draws [content] in the theme's dark look whatever the time of day: instrument dials (they are dark wells
 * on the light screen too, like the styled gauge faces) and text over photos or video.
 */
@Composable
fun OnDarkSurface(content: @Composable () -> Unit) {
    CompositionLocalProvider(LocalHubColors provides LocalHubColors.current.dark, content = content)
}

object Hub {
    val colors: HubColors @Composable get() = LocalHubColors.current
    val type: HubTypography @Composable get() = LocalHubType.current
}
