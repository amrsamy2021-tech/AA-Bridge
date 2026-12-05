package dev.caraalink.hub.ui.theme

import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp

/** Cairo type scale from the prototype (sizes in prototype px; HubRoot keeps fontScale at 1). */
@Immutable
data class HubTypography(
    /** Home clock. */
    val clock: TextStyle = style(132, FontWeight.ExtraBold, lineHeight = 1.0f),
    /** Big numbers: weather temperature, fuel consumption. */
    val display: TextStyle = style(62, FontWeight.ExtraBold, lineHeight = 1.0f),
    /** Welcome greeting, lock screens. */
    val headline: TextStyle = style(48, FontWeight.ExtraBold),
    /** Screen titles ("رحلاتي"). */
    val title: TextStyle = style(36, FontWeight.ExtraBold),
    /** Card headings, list primary lines. */
    val heading: TextStyle = style(26, FontWeight.Bold),
    val body: TextStyle = style(22, FontWeight.SemiBold),
    val label: TextStyle = style(18, FontWeight.Bold),
    val caption: TextStyle = style(16, FontWeight.Normal),
)

private fun style(size: Int, weight: FontWeight, lineHeight: Float = 1.35f) = TextStyle(
    fontFamily = Cairo, fontWeight = weight, fontSize = size.sp, lineHeight = lineHeight.em,
)

val LocalHubType = staticCompositionLocalOf { HubTypography() }
