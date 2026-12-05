package dev.caraalink.hub.ui.welcome

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.media.MediaPlayer
import android.os.SystemClock
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.util.Log
import dev.caraalink.hub.calc.Greeting
import java.io.File
import java.util.Locale
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Speaks the travel dua once per drive start (PLAN §8 row 3): phone media audio, so it reaches the car
 * speakers over Bluetooth, with GAIN_TRANSIENT_MAY_DUCK so music only dips. Text-to-speech in Arabic by
 * default, or a recording the user picked. [word] follows the audio so Welcome can light each word up.
 * Lives in the app process: leaving Welcome does not stop it, the audio finishes on its own.
 */
object DuaPlayer {
    private const val TAG = "DuaPlayer"
    /** A reconnect within this window is the same drive: do not speak again. */
    private const val SAME_DRIVE_MS = 10 * 60_000L
    private const val UTTERANCE = "hub_travel_dua"

    private val _word = MutableStateFlow(-1)
    /** Index of the word being spoken; -1 before start, [Greeting.DUA_WORDS].size when done. */
    val word: StateFlow<Int> = _word.asStateFlow()

    private val _playing = MutableStateFlow(false)
    val playing: StateFlow<Boolean> = _playing.asStateFlow()

    private var lastStartMs = 0L
    private var tts: TextToSpeech? = null
    private var media: MediaPlayer? = null
    private var focus: AudioFocusRequest? = null
    private var audio: AudioManager? = null

    private val attrs = AudioAttributes.Builder()
        .setUsage(AudioAttributes.USAGE_MEDIA)
        .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
        .build()

    /** Starts the dua unless it already ran this drive. Returns true when audio is starting. */
    @Synchronized
    fun playOncePerDrive(context: Context, file: String?, trimStartMs: Long = 0, trimEndMs: Long = 0): Boolean {
        val now = SystemClock.elapsedRealtime()
        if (_playing.value || (lastStartMs != 0L && now - lastStartMs < SAME_DRIVE_MS)) return false
        lastStartMs = now
        val ctx = context.applicationContext
        audio = ctx.getSystemService(AudioManager::class.java)
        _word.value = 0
        _playing.value = true
        requestFocus()
        val f = file?.let(::File)?.takeIf { it.canRead() }
        return if (f != null) playFile(f, trimStartMs, trimEndMs) else speak(ctx)
    }

    private fun requestFocus() {
        val req = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT_MAY_DUCK)
            .setAudioAttributes(attrs)
            .setOnAudioFocusChangeListener { }
            .build()
        focus = req
        audio?.requestAudioFocus(req)
    }

    private fun speak(ctx: Context): Boolean {
        tts = TextToSpeech(ctx) { status ->
            val engine = tts
            if (status != TextToSpeech.SUCCESS || engine == null) { finish(); return@TextToSpeech }
            val ok = engine.setLanguage(Locale("ar", "EG")).let { it >= TextToSpeech.LANG_AVAILABLE } ||
                engine.setLanguage(Locale("ar")).let { it >= TextToSpeech.LANG_AVAILABLE }
            if (!ok) { Log.w(TAG, "No Arabic TTS voice"); finish(); return@TextToSpeech }
            engine.setAudioAttributes(attrs)
            engine.setSpeechRate(0.85f)
            engine.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                override fun onStart(id: String?) { _word.value = 0 }
                override fun onRangeStart(id: String?, start: Int, end: Int, frame: Int) {
                    _word.value = Greeting.wordForChar(start)
                }
                override fun onDone(id: String?) = finish()
                @Deprecated("Deprecated in Java")
                override fun onError(id: String?) = finish()
            })
            engine.speak(Greeting.DUA_TEXT, TextToSpeech.QUEUE_FLUSH, null, UTTERANCE)
        }
        return true
    }

    /** Plays [f] between the user's trim marks (PLAN §8 row 6); the highlight spans that window only. */
    private fun playFile(f: File, trimStartMs: Long, trimEndMs: Long): Boolean = runCatching {
        val mp = MediaPlayer()
        media = mp
        mp.setAudioAttributes(attrs)
        mp.setDataSource(f.absolutePath)
        mp.setOnCompletionListener { finish() }
        mp.setOnErrorListener { _, _, _ -> finish(); true }
        mp.prepare()
        val (from, to) = Greeting.trimWindow(mp.duration.toLong(), trimStartMs, trimEndMs)
        if (from > 0) mp.seekTo(from.toInt())
        mp.start()
        // A recording has no word timing: pace the highlight by letters over the trimmed length.
        Thread {
            while (_playing.value && media === mp) {
                val pos = runCatching { mp.currentPosition.toLong() }.getOrDefault(to)
                if (pos >= to) { finish(); break }
                _word.value = Greeting.wordAt(pos - from, to - from).coerceAtMost(Greeting.DUA_WORDS.size - 1)
                Thread.sleep(80)
            }
        }.apply { isDaemon = true }.start()
        true
    }.getOrElse { Log.w(TAG, "Dua file failed", it); finish(); false }

    @Synchronized
    private fun finish() {
        _word.value = Greeting.DUA_WORDS.size
        _playing.value = false
        focus?.let { audio?.abandonAudioFocusRequest(it) }
        focus = null
        media?.runCatching { release() }
        media = null
        tts?.runCatching { shutdown() }
        tts = null
    }
}
