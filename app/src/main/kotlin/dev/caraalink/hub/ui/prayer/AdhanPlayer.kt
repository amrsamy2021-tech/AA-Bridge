package dev.caraalink.hub.ui.prayer

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.media.MediaPlayer
import android.media.RingtoneManager
import android.net.Uri
import android.util.Log
import java.io.File

/**
 * Plays the adhan when a prayer's time comes, only if the user turned `adhan_enabled` on. Other audio
 * ducks while it plays (GAIN_TRANSIENT_MAY_DUCK) and comes back after. The app bundles no adhan
 * recording: it plays `files/hub/adhan.mp3` when the user added one, otherwise the phone's notification tone.
 */
object AdhanPlayer {
    private const val TAG = "AdhanPlayer"

    fun file(context: Context): File = File(context.filesDir, "hub/adhan.mp3")

    private var player: MediaPlayer? = null
    private var focus: AudioFocusRequest? = null

    @Synchronized
    fun play(context: Context) {
        if (player != null) return
        val ctx = context.applicationContext
        val audio = ctx.getSystemService(AudioManager::class.java) ?: return
        val attrs = AudioAttributes.Builder()
            .setUsage(AudioAttributes.USAGE_MEDIA)
            .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
            .build()
        val req = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT_MAY_DUCK)
            .setAudioAttributes(attrs).setOnAudioFocusChangeListener { }.build()
        focus = req
        audio.requestAudioFocus(req)
        val own = file(ctx).takeIf { it.canRead() }?.let { Uri.fromFile(it) }
        val uri = own ?: RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION) ?: run { done(audio); return }
        runCatching {
            player = MediaPlayer().apply {
                setAudioAttributes(attrs)
                setDataSource(ctx, uri)
                setOnCompletionListener { done(audio) }
                setOnErrorListener { _, _, _ -> done(audio); true }
                prepare()
                start()
            }
        }.onFailure { Log.w(TAG, "Adhan failed", it); done(audio) }
    }

    @Synchronized
    private fun done(audio: AudioManager) {
        player?.runCatching { release() }
        player = null
        focus?.let { audio.abandonAudioFocusRequest(it) }
        focus = null
    }
}
