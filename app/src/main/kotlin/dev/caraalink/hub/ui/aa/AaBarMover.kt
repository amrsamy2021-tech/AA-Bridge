package dev.caraalink.hub.ui.aa

import android.content.SharedPreferences
import android.view.View

/**
 * Places the floating bar's view over Android Auto and moves it with the finger (PLAN §8 row 29). The view stays
 * as small as the bar, at the top-left of [area], and is shifted with its translation, so a touch anywhere else
 * still reaches Android Auto and a drag never re-lays the screen out. The place is kept as an [AaBarPosition].
 */
internal class AaBarMover(
    private val bar: View,
    private val area: View,
    private val safeRightPx: Int,
    private val prefs: SharedPreferences,
    /** Told the side the bar is closer to after each move, for the fold chevron. */
    private val onSide: (AaBarSide) -> Unit,
) {
    var position: AaBarPosition = AaBarPosition.read(prefs)
        private set

    init {
        // A fold, an unfold or a new screen size changes the room; keep the same relative place.
        val relayout = View.OnLayoutChangeListener { _, _, _, _, _, _, _, _, _ -> place(position) }
        bar.addOnLayoutChangeListener(relayout)
        area.addOnLayoutChangeListener(relayout)
        onSide(position.side)
    }

    fun place(p: AaBarPosition) {
        position = p
        val (x, y) = p.offsetPx(room())
        bar.translationX = x.toFloat()
        bar.translationY = y.toFloat()
        onSide(p.side)
    }

    /** Moves by the finger's [dx], [dy] px, kept on the screen; returns how far the bar really moved. */
    fun drag(dx: Float, dy: Float): Pair<Float, Float> {
        val r = room()
        val x = (bar.translationX + dx).coerceIn(0f, r.width.toFloat())
        val y = (bar.translationY + dy).coerceIn(0f, r.height.toFloat())
        val moved = (x - bar.translationX) to (y - bar.translationY)
        bar.translationX = x
        bar.translationY = y
        position = AaBarPosition.fromOffset(x, y, r)
        onSide(position.side)
        return moved
    }

    fun save() = AaBarPosition.save(prefs, position)

    private fun room() = AaBarPosition.Room.of(area.width, area.height, bar.width, bar.height, safeRightPx)
}
