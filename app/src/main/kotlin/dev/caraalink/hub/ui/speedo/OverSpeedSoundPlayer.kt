package dev.caraalink.hub.ui.speedo

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.media.SoundPool
import android.util.Log
import dev.caraalink.R

/**
 * The bundled alert sound (res/raw/hub_overspeed_beep) through SoundPool, so it reaches the car speakers
 * (PLAN §8 row 22 follow-up: the ToneGenerator stayed silent over the car link). Asks for transient may-duck focus
 * as navigation guidance; if that is refused (e.g. Android Auto holds focus) it plays anyway, as media. Every
 * attempt is logged under "HubOverSpeed".
 */
class SoundPoolOverSpeedSound private constructor(context: Context) : OverSpeedSound {
    private val app = context.applicationContext
    private val audio = app.getSystemService(AudioManager::class.java)
    private val navAttrs = AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_ASSISTANCE_NAVIGATION_GUIDANCE)
        .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION).build()
    private val mediaAttrs = AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA)
        .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION).build()
    private val focus = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT_MAY_DUCK)
        .setAudioAttributes(navAttrs).setWillPauseWhenDucked(false).setOnAudioFocusChangeListener { }.build()

    // Loaded up front (the Hub creates this player when it shows), so the very first beep is ready.
    private val nav: Pool? = runCatching { Pool(navAttrs, "navigation") }.onFailure { Log.w(TAG, "nav pool: ${it.message}") }.getOrNull()
    private val media: Pool? = runCatching { Pool(mediaAttrs, "media") }.onFailure { Log.w(TAG, "media pool: ${it.message}") }.getOrNull()
    private var focusGranted = false
    private var active = false

    /** One SoundPool with the beep loaded; [ready] once loading finished. */
    private inner class Pool(attrs: AudioAttributes, val name: String) {
        val pool: SoundPool = SoundPool.Builder().setMaxStreams(1).setAudioAttributes(attrs).build()
        @Volatile var ready = false
        val id: Int
        init {
            pool.setOnLoadCompleteListener { _, _, status ->
                ready = status == 0
                Log.i(TAG, "beep loaded for $name: status=$status")
            }
            id = pool.load(app, R.raw.hub_overspeed_beep, 1)
        }
        fun play(): Int = if (ready) pool.play(id, 1f, 1f, 1, 0, 1f) else 0
    }

    override fun begin() {
        runCatching {
            active = true
            val r = audio?.requestAudioFocus(focus)
            focusGranted = r == AudioManager.AUDIOFOCUS_REQUEST_GRANTED
            Log.i(TAG, "alert start: focus=${focusName(r)} musicVol=${audio?.getStreamVolume(AudioManager.STREAM_MUSIC)}/" +
                "${audio?.getStreamMaxVolume(AudioManager.STREAM_MUSIC)} active=${audio?.isMusicActive}")
        }.onFailure { Log.w(TAG, "alert start failed: ${it.message}", it) }
    }

    override fun beep() {
        runCatching {
            val played = alertChannels(focusGranted).firstNotNullOfOrNull { ch ->
                poolFor(ch)?.takeIf { it.play() != 0 }
            }
            Log.i(TAG, "beep: ${played?.let { "playing via ${it.name}" } ?: "NOT played (not loaded yet?)"}")
        }.onFailure { Log.w(TAG, "beep failed: ${it.message}", it) }
    }

    private fun poolFor(channel: AlertChannel) = when (channel) {
        AlertChannel.NAVIGATION -> nav
        AlertChannel.MEDIA -> media
    }

    override fun end() {
        if (!active) return
        active = false
        focusGranted = false
        runCatching {
            Log.i(TAG, "alert end")
            audio?.abandonAudioFocusRequest(focus)
        }.onFailure { Log.w(TAG, "alert end failed: ${it.message}", it) }
    }

    private fun focusName(r: Int?) = when (r) {
        AudioManager.AUDIOFOCUS_REQUEST_GRANTED -> "granted"
        AudioManager.AUDIOFOCUS_REQUEST_FAILED -> "refused"
        AudioManager.AUDIOFOCUS_REQUEST_DELAYED -> "delayed"
        else -> "none"
    }

    companion object {
        private const val TAG = "HubOverSpeed"
        @Volatile private var shared: SoundPoolOverSpeedSound? = null

        /** One player per process: Hub and Android Auto screens share it, and its SoundPools stay loaded. */
        fun shared(context: Context): SoundPoolOverSpeedSound =
            shared ?: synchronized(this) { shared ?: SoundPoolOverSpeedSound(context.applicationContext).also { shared = it } }
    }
}
