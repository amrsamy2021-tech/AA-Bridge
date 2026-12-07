package dev.caraalink.hub.ui.speedo

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.media.SoundPool
import android.os.Handler
import android.os.HandlerThread
import android.util.Log
import dev.caraalink.R

/**
 * The bundled alert sound (res/raw/hub_overspeed_beep) through SoundPool, so it reaches the car speakers
 * (PLAN §8 row 22 follow-up: the ToneGenerator stayed silent over the car link). Asks for transient may-duck focus
 * as navigation guidance; if that is refused (e.g. Android Auto holds focus) it plays anyway, as media. Every
 * attempt is logged under "HubOverSpeed".
 *
 * Car test 4: the repeat runs on this player's own thread, not in the screen, so a busy UI thread cannot stretch
 * or bunch the beeps; and road alerts get their own [chime] (a higher pitch on a second stream) so a camera or
 * bump chime never cuts the over-speed tone.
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

    /** Every call below runs on this thread, so the fields need no locking. */
    private val handler = Handler(HandlerThread("hub-alert-sound").apply { start() }.looper)
    private var focusGranted = false
    private var active = false
    private val repeat = object : Runnable {
        override fun run() {
            playOnce(OVERSPEED_RATE, "beep")
            handler.postDelayed(this, OVERSPEED_BEEP_MS)
        }
    }

    /** One SoundPool with the beep loaded; [ready] once loading finished. Two streams: tone and chime overlap. */
    private inner class Pool(attrs: AudioAttributes, val name: String) {
        val pool: SoundPool = SoundPool.Builder().setMaxStreams(2).setAudioAttributes(attrs).build()
        @Volatile var ready = false
        val id: Int
        init {
            pool.setOnLoadCompleteListener { _, _, status ->
                ready = status == 0
                Log.i(TAG, "beep loaded for $name: status=$status")
            }
            id = pool.load(app, R.raw.hub_overspeed_beep, 1)
        }
        fun play(rate: Float): Int = if (ready) pool.play(id, 1f, 1f, 1, 0, rate) else 0
    }

    override fun start() {
        handler.post {
            if (active) return@post
            active = true
            runCatching {
                val r = audio?.requestAudioFocus(focus)
                focusGranted = r == AudioManager.AUDIOFOCUS_REQUEST_GRANTED
                Log.i(TAG, "alert start: focus=${focusName(r)} musicVol=${audio?.getStreamVolume(AudioManager.STREAM_MUSIC)}/" +
                    "${audio?.getStreamMaxVolume(AudioManager.STREAM_MUSIC)} active=${audio?.isMusicActive}")
            }.onFailure { Log.w(TAG, "alert start failed: ${it.message}", it) }
            repeat.run()
        }
    }

    override fun stop() {
        handler.post {
            handler.removeCallbacks(repeat)
            if (!active) return@post
            active = false
            focusGranted = false
            runCatching {
                Log.i(TAG, "alert end")
                audio?.abandonAudioFocusRequest(focus)
            }.onFailure { Log.w(TAG, "alert end failed: ${it.message}", it) }
        }
    }

    /** The road alerts' chime (cameras, bumps, rest): same sound, higher, on its own stream. */
    fun chime() = handler.post { playOnce(CHIME_RATE, "chime") }

    private fun playOnce(rate: Float, what: String) {
        runCatching {
            val played = alertChannels(focusGranted).firstNotNullOfOrNull { ch ->
                poolFor(ch)?.takeIf { it.play(rate) != 0 }
            }
            Log.i(TAG, "$what: ${played?.let { "playing via ${it.name}" } ?: "NOT played (not loaded yet?)"}")
        }.onFailure { Log.w(TAG, "$what failed: ${it.message}", it) }
    }

    private fun poolFor(channel: AlertChannel) = when (channel) {
        AlertChannel.NAVIGATION -> nav
        AlertChannel.MEDIA -> media
    }

    private fun focusName(r: Int?) = when (r) {
        AudioManager.AUDIOFOCUS_REQUEST_GRANTED -> "granted"
        AudioManager.AUDIOFOCUS_REQUEST_FAILED -> "refused"
        AudioManager.AUDIOFOCUS_REQUEST_DELAYED -> "delayed"
        else -> "none"
    }

    companion object {
        private const val TAG = "HubOverSpeed"
        /** The over-speed tone plays at its recorded pitch, as in the build Amr liked (7b04980). */
        private const val OVERSPEED_RATE = 1f
        private const val CHIME_RATE = 1.35f
        @Volatile private var shared: SoundPoolOverSpeedSound? = null

        /** One player per process: Hub and Android Auto screens share it, and its SoundPools stay loaded. */
        fun shared(context: Context): SoundPoolOverSpeedSound =
            shared ?: synchronized(this) { shared ?: SoundPoolOverSpeedSound(context.applicationContext).also { shared = it } }
    }
}
