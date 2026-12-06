package dev.caraalink.hub.ui.aa

import android.content.Context
import android.view.MotionEvent
import android.widget.FrameLayout
import androidx.compose.ui.geometry.Offset

/**
 * Holds the floating bar and notes where the finger is, in its parent's coordinates, before the bar's Compose
 * content sees the event. Compose's own positions can lag a frame when the view is moved by its translation,
 * so the bar is dragged from these instead ([AaBarMover]).
 */
internal class FingerFrame(context: Context) : FrameLayout(context) {
    /** The finger at the last touch event, and where it went down. */
    var finger: Offset = Offset.Zero
        private set
    var down: Offset = Offset.Zero
        private set

    override fun dispatchTouchEvent(ev: MotionEvent): Boolean {
        // The parent hands the event over in this view's coordinates, worked out from its current place.
        finger = Offset(ev.x + x, ev.y + y)
        if (ev.actionMasked == MotionEvent.ACTION_DOWN) down = finger
        return super.dispatchTouchEvent(ev)
    }
}
