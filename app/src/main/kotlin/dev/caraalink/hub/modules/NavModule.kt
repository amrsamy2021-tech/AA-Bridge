package dev.caraalink.hub.modules

import android.content.Context
import dev.caraalink.hub.core.NavSource
import dev.caraalink.hub.media.LiveNavSource

/** Live [NavSource] (WS3): Google Maps' next turn, read from its navigation notification by HubNotificationListener. */
object NavModule {
    @Suppress("UNUSED_PARAMETER") // access is requested once, by MediaModule
    fun create(context: Context): NavSource = LiveNavSource
}
