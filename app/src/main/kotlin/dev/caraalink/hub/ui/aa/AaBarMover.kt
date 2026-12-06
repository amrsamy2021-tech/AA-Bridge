package dev.caraalink.hub.ui.aa

import android.content.SharedPreferences
import android.view.MotionEvent
import android.view.View

/**
 * Places the floating bar's view over Android Auto and moves it with the finger (PLAN §8 row 29). The view stays
 * as small as the bar, at the top-left of [area], and is shifted with its translation, so a touch anywhere else
 * still reaches Android Auto and a drag never re-lays the screen out. The place is kept as an [AaBarPosition].
 *
 * The finger is followed in screen coordinates (the events' raw x/y), not in the bar's own: the bar moves under
 * the finger, so its local coordinates would drift. Compose only says when a drag starts, moves and ends.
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
        bar.setOnTouchListener { _, ev ->
            if (ev.actionMasked == MotionEvent.ACTION_DOWN) {
                downRaw = ev.rawX to ev.rawY
                downAt = bar.translationX to bar.translationY
            }
            raw = ev.rawX to ev.rawY
            false // Compose still gets every event
        }
    }

    /** The finger now, and where it and the bar were when it went down (so the touch slop isn't lost). */
    private var raw = 0f to 0f
    private var downRaw = 0f to 0f
    private var downAt = 0f to 0f

    /** Implements the grip's drag callbacks. */
    val drag = object : BarDrag {
        override fun start() = Unit

        override fun move() = moveTo(downAt.first + raw.first - downRaw.first, downAt.second + raw.second - downRaw.second)

        override fun end() = save()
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

    private fun room() = AaBarPosition.Room.of(area.width, area.height, bar.width, bar.height, safeRightPx)
}

/** A drag on the bar's grip (or its folded chip), as Compose sees it; the mover follows the finger itself. */
interface BarDrag {
    fun start()
    fun move()
    fun end()
}
