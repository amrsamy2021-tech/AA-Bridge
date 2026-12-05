package dev.caraalink.hub.modules

import android.content.Context
import dev.caraalink.hub.core.MediaSource
import dev.caraalink.hub.media.LiveMediaSource
import dev.caraalink.hub.media.NotificationAccess

/**
 * Live [MediaSource] (WS3): the phone's active media session, read by HubNotificationListener.
 * Empty (null now playing) until the user allows notification access; asks for it once on the phone.
 */
object MediaModule {
    fun create(context: Context): MediaSource {
        NotificationAccess.promptOnce(context)
        NotificationAccess.rebind(context)
        return LiveMediaSource
    }
}
