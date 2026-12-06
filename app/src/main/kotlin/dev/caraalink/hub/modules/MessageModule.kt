package dev.caraalink.hub.modules

import android.content.Context
import dev.caraalink.hub.core.MessageSource
import dev.caraalink.hub.core.fakes.HubFakes

/** WS8 replaces this body with the live MessageSource (FEATURES-v3); until then the shared quiet fake. */
object MessageModule {
    @Suppress("UNUSED_PARAMETER")
    fun create(context: Context): MessageSource = HubFakes.shared.messages
}
