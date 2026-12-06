package dev.caraalink.hub.modules

import android.content.Context
import dev.caraalink.hub.core.MotionEvents
import dev.caraalink.hub.core.fakes.HubFakes

/** WS7 replaces this body with the live MotionEvents (FEATURES-v3); until then the shared quiet fake. */
object MotionModule {
    @Suppress("UNUSED_PARAMETER")
    fun create(context: Context): MotionEvents = HubFakes.shared.motion
}
