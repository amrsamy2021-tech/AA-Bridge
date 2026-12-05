package dev.caraalink.hub.media

import android.service.notification.NotificationListenerService

/**
 * Declared by WS0 so the manifest is stable; WS3 fills it in (media sessions and Maps turn-by-turn).
 * Does nothing until the user grants notification access, and nothing yet after that either.
 */
class HubNotificationListener : NotificationListenerService()
