package dev.caraalink.hub.modules

import android.content.Context
import dev.caraalink.hub.core.MessageSource
import dev.caraalink.hub.messages.live.LiveMessageSource

/** WS8 driving mode: messages from the notification listener (works once notification access is allowed). */
object MessageModule {
    @Suppress("UNUSED_PARAMETER")
    fun create(context: Context): MessageSource = LiveMessageSource
}
