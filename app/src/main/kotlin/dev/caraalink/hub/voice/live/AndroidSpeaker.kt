package dev.caraalink.hub.voice.live

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import dev.caraalink.hub.voice.Speaker
import java.util.Locale

/**
 * Speaks answers with the phone's text-to-speech in Egyptian Arabic (falls back to any Arabic voice).
 * Music is ducked, not paused, while it talks. The engine starts on the first answer, not with the app.
 */
class AndroidSpeaker(context: Context) : Speaker {

    private val context = context.applicationContext
    private val audio = this.context.getSystemService(AudioManager::class.java)
    private val attributes = AudioAttributes.Builder()
        .setUsage(AudioAttributes.USAGE_ASSISTANCE_NAVIGATION_GUIDANCE)
        .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
        .build()
    private val focus = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT_MAY_DUCK)
        .setAudioAttributes(attributes)
        .build()

    private var tts: TextToSpeech? = null
    private var ready = false
    private var queued: String? = null

    override fun say(text: String) {
        val engine = tts
        if (engine == null) {
            queued = text
            tts = TextToSpeech(context) { status -> onInit(status) }
            return
        }
        if (!ready) { queued = text; return }
        audio.requestAudioFocus(focus)
        engine.speak(text, TextToSpeech.QUEUE_FLUSH, null, UTTERANCE)
    }

    override fun stop() {
        queued = null
        tts?.stop()
        audio.abandonAudioFocusRequest(focus)
    }

    private fun onInit(status: Int) {
        val engine = tts ?: return
        if (status != TextToSpeech.SUCCESS) { tts = null; return }
        val egypt = engine.setLanguage(Locale("ar", "EG"))
        if (egypt < TextToSpeech.LANG_AVAILABLE) engine.setLanguage(Locale("ar"))
        engine.setAudioAttributes(attributes)
        engine.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
            override fun onStart(utteranceId: String?) = Unit
            override fun onDone(utteranceId: String?) { audio.abandonAudioFocusRequest(focus) }
            @Deprecated("Deprecated in Java")
            override fun onError(utteranceId: String?) { audio.abandonAudioFocusRequest(focus) }
        })
        ready = true
        queued?.let { queued = null; say(it) }
    }

    private companion object {
        const val UTTERANCE = "hub-voice"
    }
}
