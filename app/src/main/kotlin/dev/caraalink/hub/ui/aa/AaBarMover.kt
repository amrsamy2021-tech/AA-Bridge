package dev.caraalink.hub.ui.aa

import android.content.SharedPreferences
import android.view.View
import androidx.compose.ui.geometry.Offset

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
        // A new screen size: same relative place.
        area.addOnLayoutChangeListener { _, l, t, r, b, ol, ot, or, ob ->
            if (r - l != or - ol || b - t != ob - ot) place(position)
        }
        // The bar itself grew or shrank (a fold, the clock ticking to 10:00): keep its nearer edge where it is,
        // so it never creeps across the screen. Its first layout places it from the saved place.
        bar.addOnLayoutChangeListener { _, l, _, r, _, ol, _, or, _ ->
            when {
                or - ol == 0 -> place(position)
                r - l != or - ol -> moveTo(
                    AaBarPosition.keepEdge(bar.translationX, or - ol, r - l, position.side),
                    bar.translationY,
                )
            }
        }
        onSide(position.side)
    }

    /** Where the finger went down, in the view's coordinates plus its translation then, and the bar's place then. */
    private var anchor = Offset.Zero
    private var downAt = Offset.Zero

    /**
     * Follows the grip's drag. Compose gives the finger relative to the bar *as it is now*, and the bar moves
     * under the finger, so the finger's place on the screen is that plus the bar's current translation.
     */
    val drag = object : BarDrag {
        override fun start(at: Offset) {
            downAt = translation()
            anchor = at + downAt
        }

        override fun move(at: Offset) {
            val target = downAt + (at + translation() - anchor)
            moveTo(target.x, target.y)
        }

        override fun end(completed: Boolean) = save()
    }

    fun place(p: AaBarPosition) {
        position = p
        val (x, y) = p.offsetPx(room())
        bar.translationX = x.toFloat()
        bar.translationY = y.toFloat()
        onSide(p.side)
    }

    /** Puts the bar's top-left at [left], [top] px, kept on the screen and clear of the overscan. */
    fun moveTo(left: Float, top: Float) {
        val r = room()
        bar.translationX = left.coerceIn(0f, r.width.toFloat())
        bar.translationY = top.coerceIn(0f, r.height.toFloat())
        position = AaBarPosition.fromOffset(bar.translationX, bar.translationY, r)
        onSide(position.side)
    }

    fun save() = AaBarPosition.save(prefs, position)

    private fun translation() = Offset(bar.translationX, bar.translationY)

    private fun room() = AaBarPosition.Room.of(area.width, area.height, bar.width, bar.height, safeRightPx)
}

/**
 * A drag on the bar's grip (or its folded chip). [start] and [move] get the finger in the dragged element's own
 * coordinates; [end] is told whether the finger lifted (false when the gesture was cancelled).
 */
interface BarDrag {
    fun start(at: Offset)
    fun move(at: Offset)
    fun end(completed: Boolean)
}
