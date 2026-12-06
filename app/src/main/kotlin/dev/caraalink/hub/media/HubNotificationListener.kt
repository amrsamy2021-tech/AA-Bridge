package dev.caraalink.hub.media

import android.app.Notification
import android.content.ComponentName
import android.graphics.Bitmap
import android.graphics.drawable.BitmapDrawable
import android.graphics.drawable.Icon
import android.media.MediaMetadata
import android.media.session.MediaController
import android.media.session.MediaSessionManager
import android.media.session.PlaybackState
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import dev.caraalink.diagnostics.DiagnosticLogger
import dev.caraalink.hub.core.MediaCmd
import dev.caraalink.hub.messages.live.LiveMessageSource

/**
 * Feeds the Hub's now playing ([LiveMediaSource]) from the phone's active media sessions, and its next turn
 * ([LiveNavSource]) from Google Maps' navigation notification. Runs only after the user allows notification
 * access (Hub settings has the button, see [NotificationAccess]); reads nothing else and keeps nothing.
 */
class HubNotificationListener : NotificationListenerService() {

    private val main = Handler(Looper.getMainLooper())
    private var sessions: MediaSessionManager? = null
    private var watched: List<MediaController> = emptyList()
    private var shown: MediaController? = null
    private val logger by lazy { DiagnosticLogger(this, "hub-media") }

    private val controllerCallback = object : MediaController.Callback() {
        override fun onMetadataChanged(metadata: MediaMetadata?) = refreshMedia()
        override fun onPlaybackStateChanged(state: PlaybackState?) = refreshMedia()
        override fun onSessionDestroyed() = refreshSessions(null)
    }

    private val sessionsChanged = MediaSessionManager.OnActiveSessionsChangedListener { refreshSessions(it) }

    /** Moves the progress bar on once a second while something plays. */
    private val tick = object : Runnable {
        override fun run() {
            refreshMedia()
            if (LiveMediaSource.nowPlaying.value?.playing == true) main.postDelayed(this, 1_000)
        }
    }

    override fun onListenerConnected() {
        super.onListenerConnected()
        val manager = getSystemService(MediaSessionManager::class.java)
        sessions = manager
        runCatching {
            manager.addOnActiveSessionsChangedListener(sessionsChanged, ComponentName(this, javaClass), main)
        }.onFailure { logger.log("media sessions unavailable: $it") }
        refreshSessions(null)
        runCatching { activeNotifications }.getOrNull()?.forEach { onNotificationPosted(it) }
    }

    override fun onListenerDisconnected() {
        runCatching { sessions?.removeOnActiveSessionsChangedListener(sessionsChanged) }
        watched.forEach { it.unregisterCallback(controllerCallback) }
        watched = emptyList()
        shown = null
        main.removeCallbacks(tick)
        LiveMediaSource.controls = null
        LiveMediaSource.publish(null)
        LiveNavSource.publish(null)
        super.onListenerDisconnected()
    }

    private fun refreshSessions(list: List<MediaController>?) {
        val now = list ?: runCatching {
            sessions?.getActiveSessions(ComponentName(this, javaClass))
        }.getOrNull().orEmpty()
        watched.forEach { it.unregisterCallback(controllerCallback) }
        watched = now
        now.forEach { it.registerCallback(controllerCallback, main) }
        refreshMedia()
    }

    private fun refreshMedia() {
        val snapshots = watched.map { it to snapshot(it) }
        val pick = NowPlayingMapper.pick(snapshots.map { it.second })
        val controller = snapshots.firstOrNull { it.second === pick }?.first
        shown = controller
        LiveMediaSource.controls = controller?.let { c -> { cmd: MediaCmd -> control(c, cmd) } }
        val value = NowPlayingMapper.toNowPlaying(pick, SystemClock.elapsedRealtime())
        LiveMediaSource.publish(value)
        main.removeCallbacks(tick)
        if (value?.playing == true) main.postDelayed(tick, 1_000)
    }

    private fun control(c: MediaController, cmd: MediaCmd) = main.post {
        val t = c.transportControls
        when (cmd) {
            MediaCmd.PLAY_PAUSE ->
                if (NowPlayingMapper.isPlaying(c.playbackState?.state ?: 0)) t.pause() else t.play()
            MediaCmd.NEXT -> t.skipToNext()
            MediaCmd.PREVIOUS -> t.skipToPrevious()
        }
    }

    override fun onNotificationPosted(sbn: StatusBarNotification) {
        LiveMessageSource.onPosted(this, sbn) // WS8 driving mode: WhatsApp / SMS / missed calls
        if (!sbn.packageName.startsWith(MapsNavParser.MAPS_PACKAGE)) return
        val fields = fieldsOf(sbn)
        val step = MapsNavParser.parse(fields)
        // Only the turn-by-turn notification sets or clears the card; Maps' other notifications leave it.
        if (step != null) LiveNavSource.publish(step) else logger.log("maps notification not a turn: ${fields.copy(icon = null)}")
    }

    override fun onNotificationRemoved(sbn: StatusBarNotification) {
        LiveMessageSource.onRemoved(sbn)
        if (!sbn.packageName.startsWith(MapsNavParser.MAPS_PACKAGE)) return
        val stillNavigating = runCatching { activeNotifications }.getOrNull().orEmpty()
            .any { it.key != sbn.key && it.packageName.startsWith(MapsNavParser.MAPS_PACKAGE) && MapsNavParser.parse(fieldsOf(it)) != null }
        if (!stillNavigating) LiveNavSource.publish(null)
    }

    private fun fieldsOf(sbn: StatusBarNotification): NotificationFields {
        val n = sbn.notification
        val x = n.extras
        return NotificationFields(
            packageName = sbn.packageName,
            ongoing = sbn.isOngoing,
            category = n.category,
            title = x.getCharSequence(Notification.EXTRA_TITLE)?.toString(),
            text = x.getCharSequence(Notification.EXTRA_TEXT)?.toString(),
            subText = x.getCharSequence(Notification.EXTRA_SUB_TEXT)?.toString(),
            bigText = x.getCharSequence(Notification.EXTRA_BIG_TEXT)?.toString(),
            icon = runCatching { n.getLargeIcon()?.let(::bitmapOf) }.getOrNull(),
        )
    }

    private fun bitmapOf(icon: Icon): Bitmap? =
        (icon.loadDrawable(this) as? BitmapDrawable)?.bitmap

    private fun snapshot(c: MediaController): MediaSnapshot {
        val m = c.metadata
        val p = c.playbackState
        return MediaSnapshot(
            packageName = c.packageName,
            title = m?.getString(MediaMetadata.METADATA_KEY_TITLE) ?: m?.getString(MediaMetadata.METADATA_KEY_DISPLAY_TITLE),
            artist = m?.getString(MediaMetadata.METADATA_KEY_ARTIST) ?: m?.getString(MediaMetadata.METADATA_KEY_ALBUM_ARTIST)
                ?: m?.getString(MediaMetadata.METADATA_KEY_DISPLAY_SUBTITLE),
            art = m?.getBitmap(MediaMetadata.METADATA_KEY_ALBUM_ART) ?: m?.getBitmap(MediaMetadata.METADATA_KEY_ART)
                ?: m?.getBitmap(MediaMetadata.METADATA_KEY_DISPLAY_ICON),
            state = p?.state ?: PlaybackState.STATE_NONE,
            positionMs = p?.position?.takeIf { it != PlaybackState.PLAYBACK_POSITION_UNKNOWN },
            durationMs = m?.getLong(MediaMetadata.METADATA_KEY_DURATION),
            positionAtMs = p?.lastPositionUpdateTime,
            speed = p?.playbackSpeed ?: 1f,
        )
    }
}
