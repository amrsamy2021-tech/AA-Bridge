package dev.caraalink.hub.road

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.util.Log
import dev.caraalink.hub.alerts.AlertMute
import dev.caraalink.hub.ui.speedo.SoundPoolOverSpeedSound
import java.util.Locale
import java.util.concurrent.atomic.AtomicInteger

/**
 * Speaks road alerts over the car: the over-speed chime first (it already reaches the car speakers, PLAN §8
 * row 22), then the phrase through Android's text-to-speech as navigation guidance, with its own transient
 * may-duck focus so music ducks. Without an Arabic voice on the phone, or with voice off, the chime alone plays.
 */
class RoadVoice(
    context: Context,
    private val voiceOn: () -> Boolean,
    private val mute: AlertMute = AlertMute.shared,
) {
    private val chime = SoundPoolOverSpeedSound.shared(context)
    private val audio = context.getSystemService(AudioManager::class.java)
    private val attrs = AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_ASSISTANCE_NAVIGATION_GUIDANCE)
        .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH).build()
    private val focus = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT_MAY_DUCK)
        .setAudioAttributes(attrs).setWillPauseWhenDucked(false).setOnAudioFocusChangeListener { }.build()
    private val ids = AtomicInteger()
    @Volatile private var ready = false
    private val tts: TextToSpeech = TextToSpeech(context.applicationContext) { status ->
        ready = status == TextToSpeech.SUCCESS && pickArabic()
        Log.i(TAG, "tts ready=$ready")
    }

    init {
        tts.setAudioAttributes(attrs)
        tts.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
            override fun onStart(utteranceId: String?) = Unit
            override fun onDone(utteranceId: String?) = release()
            @Deprecated("Deprecated in Java")
            override fun onError(utteranceId: String?) = release()
        })
    }

    /** [alert] = a warning (camera, bump, rest), silent in emergency mode; false = feedback the driver asked for. */
    fun say(text: String, alert: Boolean = true) {
        if (alert && mute.emergency) return
        chime.chime()
        val speak = ready && voiceOn()
        if (speak) {
            runCatching { audio?.requestAudioFocus(focus) }
            // QUEUE_FLUSH: a newer alert (200 m) replaces an older one still talking (500 m).
            tts.speak(text, TextToSpeech.QUEUE_FLUSH, null, "road-${ids.incrementAndGet()}")
        }
        Log.i(TAG, "say: $text (voice=$speak)")
    }

    private fun release() {
        runCatching { audio?.abandonAudioFocusRequest(focus) }
    }

    fun shutdown() = runCatching { tts.shutdown() }

    private fun pickArabic(): Boolean = listOf(Locale("ar", "EG"), Locale("ar")).any { l ->
        tts.isLanguageAvailable(l) >= TextToSpeech.LANG_AVAILABLE && tts.setLanguage(l) >= TextToSpeech.LANG_AVAILABLE
    }

    private companion object { const val TAG = "HubRoad" }
}
