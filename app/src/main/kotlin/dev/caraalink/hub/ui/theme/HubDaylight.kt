package dev.caraalink.hub.ui.theme

import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color

// The daylight look: dark ink on a cool off-white screen, for the car in the sun. The night cockpit stays the
// look after Maghrib; dials, the over-speed card and the Waiting screen keep their dark look (OnDarkSurface).

/** Deep slate: the ink of text, hairlines and tracks on the daylight look. */
private val Ink = Color(0xFF0E1D2A)

/** Blue-grey of the soft shadows under daylight glass. */
private val ShadowSlate = Color(0xFF1B2B3B)

/**
 * Frosted white glass that lifts off the light screen with a faint, airy shadow and a crisp hairline rim, rather
 * than a dark drop shadow (Amr: the first shadows were harsh and not clean).
 */
private val DaylightGlass = HubGlassStyle(
    shadowDeep = ShadowSlate.copy(alpha = 0.07f),
    shadowContact = ShadowSlate.copy(alpha = 0.05f),
    base = Color.White.copy(alpha = 0.80f),
    fillTop = Color.White.copy(alpha = 0.75f),
    fillMid = Color.White.copy(alpha = 0.40f),
    fillBottom = Color.White.copy(alpha = 0.55f),
    rim = listOf(Color.White, Ink.copy(alpha = 0.06f), Ink.copy(alpha = 0.08f), Ink.copy(alpha = 0.16f)),
    highlight = Color.White,
    pill = Color.White.copy(alpha = 0.90f),
    bar = Color.White.copy(alpha = 0.86f),
    barShadow = ShadowSlate.copy(alpha = 0.10f),
    barRing = Ink.copy(alpha = 0.10f),
    sheen = Color.White,
    glowStrength = 0.35f,
    buttonShade = 0.25f,
)

private val DaylightMap = HubMapColors(
    base = Color(0xFFE6EBF0), road = Color.White, park = Color(0xFFD3E7D8), vignette = Color(0xFF8FA3B5).copy(alpha = 0.25f),
)

/**
 * This theme in the daylight look, with [accent1] and [accent2] as its accents: the theme's own hues, deepened so
 * they keep contrast on white in direct sun. The [aaTile] and the tile colours stay, they carry white text.
 */
fun HubColors.inDaylight(accent1: Color, accent2: Color): HubColors = copy(
    accent1 = accent1,
    accent2 = accent2,
    background = Color(0xFFEEF2F6),
    backgroundTop = Color.White,
    backgroundBottom = Color(0xFFDCE3EA),
    card = Color.White.copy(alpha = 0.70f),
    cardBorder = Ink.copy(alpha = 0.10f),
    text = Color(0xFF13212D),
    textStrong = Color(0xFF050E16),
    muted = Color(0xFF4F6475),
    label = Color(0xFF586C7E),
    subtle = Color(0xFF3F5365),
    track = Ink.copy(alpha = 0.08f),
    hot = Color(0xFFD92D33),
    warn = Color(0xFFB7791F),
    go = Color(0xFF0A9367),
    baseTop = Color(0xFFF5F8FB),
    baseBottom = Color(0xFFDCE3EA),
    poolTopLeft = Color.White,
    poolStrength = 0.9f,
    isLight = true,
    ink = Ink,
    control = Color.White,
    glass = DaylightGlass,
    numeral = Brush.verticalGradient(listOf(Color(0xFF0A1520), Color(0xFF34495C))),
    numeralHot = Brush.verticalGradient(listOf(Color(0xFFF2555C), Color(0xFFB3141A))),
    map = DaylightMap,
    darkTwin = this,
)
