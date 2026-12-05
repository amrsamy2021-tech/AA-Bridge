package dev.caraalink.hub.ui.home

import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.layout
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.Constraints

/**
 * Cairo's ascent and descent add up to about 1.9 em, and a line height below that does not shrink the
 * text box, so a big number takes almost twice its size in a column. This reports [height] instead and
 * centres the glyphs in it; they still draw in full, outside the box if they need to.
 */
internal fun Modifier.tightLine(height: Dp): Modifier = layout { m, c ->
    val p = m.measure(c.copy(minHeight = 0, maxHeight = Constraints.Infinity))
    val h = height.roundToPx().coerceAtMost(if (c.hasBoundedHeight) c.maxHeight else Int.MAX_VALUE)
    layout(p.width, h) { p.place(0, (h - p.height) / 2) }
}
