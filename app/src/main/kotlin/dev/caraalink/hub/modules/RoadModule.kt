package dev.caraalink.hub.modules

import android.content.Context
import dev.caraalink.hub.core.RoadSource
import dev.caraalink.hub.core.fakes.HubFakes

/** WS7 replaces this body with the live RoadSource (FEATURES-v3); until then the shared quiet fake. */
object RoadModule {
    @Suppress("UNUSED_PARAMETER")
    fun create(context: Context): RoadSource = HubFakes.shared.road
}
