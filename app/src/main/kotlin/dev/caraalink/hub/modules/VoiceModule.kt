package dev.caraalink.hub.modules

import android.content.Context
import dev.caraalink.hub.core.VoiceSource
import dev.caraalink.hub.core.fakes.HubFakes

/** WS8 replaces this body with the live VoiceSource (FEATURES-v3); until then the shared quiet fake. */
object VoiceModule {
    @Suppress("UNUSED_PARAMETER")
    fun create(context: Context): VoiceSource = HubFakes.shared.voice
}
