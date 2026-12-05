package dev.caraalink.hub.ui.theme

import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.text.ExperimentalTextApi
import androidx.compose.ui.text.PlatformTextStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.LineHeightStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp

/** Cairo type scale from the prototype (sizes in prototype px; HubRoot keeps fontScale at 1). */
@Immutable
data class HubTypography(
    /** Home clock: Cairo ExtraLight 150 (PLAN §9). Add [numerals] for the gradient fill. */
    val clock: TextStyle = style(150, FontWeight.ExtraLight, lineHeight = 1.0f),
    /** Big numbers: Cairo Light (PLAN §9). Add [numerals] for the gradient fill. */
    val number: TextStyle = style(62, FontWeight.Light, lineHeight = 1.0f),
    /** Big numbers: weather temperature, fuel consumption. Kept for older screens; prefer [number]. */
    val display: TextStyle = style(62, FontWeight.Light, lineHeight = 1.0f),
    /** Welcome greeting, lock screens. */
    val headline: TextStyle = style(48, FontWeight.ExtraBold),
    /** Screen titles ("رحلاتي"). */
    val title: TextStyle = style(36, FontWeight.ExtraBold),
    /** Card headings, list primary lines. */
    val heading: TextStyle = style(26, FontWeight.Bold),
    val body: TextStyle = style(22, FontWeight.SemiBold),
    /** Labels under numbers: Cairo 600 in Hub.colors.label. */
    val label: TextStyle = style(18, FontWeight.SemiBold),
    val caption: TextStyle = style(16, FontWeight.Normal),
)

private fun style(size: Int, weight: FontWeight, lineHeight: Float = 1.35f) = TextStyle(
    fontFamily = Cairo, fontWeight = weight, fontSize = size.sp, lineHeight = lineHeight.em,
    platformStyle = PlatformTextStyle(includeFontPadding = false),
    lineHeightStyle = LineHeightStyle(LineHeightStyle.Alignment.Center, LineHeightStyle.Trim.Both),
)

/** White to #A9BCCB, top to bottom: the fill of every big number (PLAN §9). */
val NumeralBrush: Brush = Brush.verticalGradient(listOf(Color.White, Color(0xFFA9BCCB)))

/** Over the speed limit: #FFB3B5 to #FF5A5F. */
val NumeralHotBrush: Brush = Brush.verticalGradient(listOf(Color(0xFFFFB3B5), Color(0xFFFF5A5F)))

/** Gradient-filled, tabular numerals. [hot] = the red over-limit fill. */
@OptIn(ExperimentalTextApi::class)
fun TextStyle.numerals(hot: Boolean = false): TextStyle =
    copy(brush = if (hot) NumeralHotBrush else NumeralBrush, fontFeatureSettings = "tnum")

/** A soft coloured glow behind text (the clock uses accent two at 30%, blur 24). */
fun TextStyle.glow(color: Color, blur: Float = 24f): TextStyle = copy(shadow = Shadow(color, Offset.Zero, blur))

val LocalHubType = staticCompositionLocalOf { HubTypography() }
