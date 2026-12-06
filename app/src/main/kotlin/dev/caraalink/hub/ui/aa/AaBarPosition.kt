package dev.caraalink.hub.ui.aa

import android.content.SharedPreferences
import kotlin.math.roundToInt

/**
 * Where the floating bar sits over Android Auto (PLAN §8 row 29), as fractions of the room it can move in:
 * x 0 = left edge, 1 = right edge (short of the overscanned strip); y 0 = top, 1 = bottom. Fractions keep the
 * place when the bar folds to a chip or the screen size changes. Stored as `hub_aa_bar_pos` = "x,y".
 */
data class AaBarPosition(val x: Float, val y: Float) {

    /** The corner side it is closer to: the fold chevron points there and the phone setting shows it. */
    val side: AaBarSide get() = if (x > 0.5f) AaBarSide.RIGHT else AaBarSide.LEFT

    /** Snapped to the other side, same height (the car's ⇄ button). */
    fun flipped(): AaBarPosition = copy(x = if (side == AaBarSide.RIGHT) 0f else 1f)

    fun onSide(s: AaBarSide): AaBarPosition = copy(x = if (s == AaBarSide.RIGHT) 1f else 0f)

    /** Top-left of the bar's view, in px, inside a [room] it may move in. */
    fun offsetPx(room: Room): Pair<Int, Int> = (x * room.width).roundToInt() to (y * room.height).roundToInt()

    fun encode(): String = "$x,$y"

    /** How far the bar's view can move: the area less the view and the overscanned right strip. */
    data class Room(val width: Int, val height: Int) {
        companion object {
            fun of(areaWidth: Int, areaHeight: Int, viewWidth: Int, viewHeight: Int, safeRightPx: Int) = Room(
                (areaWidth - viewWidth - safeRightPx).coerceAtLeast(0),
                (areaHeight - viewHeight).coerceAtLeast(0),
            )
        }
    }

    companion object {
        const val PREF = "hub_aa_bar_pos"

        val TOP_LEFT = AaBarPosition(0f, 0f)

        /** The position for a view whose top-left is at [left], [top] px, clamped into [room]. */
        /** The bar's new left after its width went from [oldWidth] to [newWidth]: the edge on its [side] stays put. */
        fun keepEdge(left: Float, oldWidth: Int, newWidth: Int, side: AaBarSide): Float =
            if (side == AaBarSide.RIGHT) left - (newWidth - oldWidth) else left

        fun fromOffset(left: Float, top: Float, room: Room): AaBarPosition = AaBarPosition(
            if (room.width == 0) 0f else (left / room.width).coerceIn(0f, 1f),
            if (room.height == 0) 0f else (top / room.height).coerceIn(0f, 1f),
        )

        fun decode(value: String?): AaBarPosition? {
            val parts = value?.split(',') ?: return null
            if (parts.size != 2) return null
            val x = parts[0].toFloatOrNull() ?: return null
            val y = parts[1].toFloatOrNull() ?: return null
            return AaBarPosition(x.coerceIn(0f, 1f), y.coerceIn(0f, 1f))
        }

        /** The saved place, or the top corner of the older side setting (`hub_aa_bar_side`). */
        fun read(prefs: SharedPreferences): AaBarPosition =
            decode(prefs.getString(PREF, null)) ?: TOP_LEFT.onSide(AaBarSide.read(prefs))

        fun save(prefs: SharedPreferences, position: AaBarPosition) {
            prefs.edit().putString(PREF, position.encode()).apply()
        }
    }
}
