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
import dev.caraalink.R
import dev.caraalink.hub.calc.Greeting
import java.io.File
import java.util.Locale
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Speaks the travel dua once per drive start (PLAN §8 row 3): phone media audio, so it reaches the car
 * speakers over Bluetooth, with GAIN_TRANSIENT_MAY_DUCK so music only dips. Text-to-speech in Arabic by
 * (one utterance per line), the Saudia recording shipped in the app (default), or a recording the user picked (lines paced by length over the trimmed
 * clip). [line] follows the audio so Welcome can show the line being said.
 * Lives in the app process: leaving Welcome does not stop it, the audio finishes on its own.
 */
object DuaPlayer {
    private const val TAG = "DuaPlayer"
    /** A reconnect within this window is the same drive: do not speak again. */
    private const val SAME_DRIVE_MS = 10 * 60_000L
    private const val UTTERANCE = "hub_travel_dua_"

    private val _line = MutableStateFlow(-1)
    /** Index of the line being said; -1 before start, [Greeting.DUA_LINES].size when done. */
    val line: StateFlow<Int> = _line.asStateFlow()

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
    fun playOncePerDrive(
        context: Context, file: String?, trimStartMs: Long = 0, trimEndMs: Long = 0, bundled: Boolean = false,
        lineStartsMs: List<Long>? = null,
        /** The user pressed the dua button (PLAN §8 row 21): play even if it was said this drive. */
        force: Boolean = false,
    ): Boolean {
        val now = SystemClock.elapsedRealtime()
        if (_playing.value || (!force && lastStartMs != 0L && now - lastStartMs < SAME_DRIVE_MS)) return false
        lastStartMs = now
        val ctx = context.applicationContext
        audio = ctx.getSystemService(AudioManager::class.java)
        _line.value = 0
        _playing.value = true
        requestFocus()
        val f = file?.let(::File)?.takeIf { it.canRead() }
        return when {
            f != null -> playFile(trimStartMs, trimEndMs, lineStartsMs) { it.setDataSource(f.absolutePath) }
            // The shipped Saudia recording is already cut to the dua: no trim.
            bundled -> playFile(0, 0, lineStartsMs) { mp ->
                ctx.resources.openRawResourceFd(R.raw.hub_dua_saudia).use { fd ->
                    mp.setDataSource(fd.fileDescriptor, fd.startOffset, fd.length)
                }
            }
            else -> speak(ctx)
        }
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
            val last = Greeting.DUA_LINES.size - 1
            fun index(id: String?) = id?.removePrefix(UTTERANCE)?.toIntOrNull()
            engine.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                override fun onStart(id: String?) { index(id)?.let { _line.value = it } }
                override fun onDone(id: String?) { if (index(id) == last) finish() }
                @Deprecated("Deprecated in Java")
                override fun onError(id: String?) = finish()
            })
            Greeting.DUA_LINES.forEachIndexed { i, text ->
                engine.speak(text, if (i == 0) TextToSpeech.QUEUE_FLUSH else TextToSpeech.QUEUE_ADD, null, UTTERANCE + i)
            }
        }
        return true
    }

    /** Plays a recording between the user's trim marks (PLAN §8 row 6); the highlight spans that window only. */
    private fun playFile(trimStartMs: Long, trimEndMs: Long, marks: List<Long>?, source: (MediaPlayer) -> Unit): Boolean = runCatching {
        val mp = MediaPlayer()
        media = mp
        mp.setAudioAttributes(attrs)
        source(mp)
        mp.setOnCompletionListener { finish() }
        mp.setOnErrorListener { _, _, _ -> finish(); true }
        mp.prepare()
        val (from, to) = Greeting.trimWindow(mp.duration.toLong(), trimStartMs, trimEndMs)
        if (from > 0) mp.seekTo(from.toInt())
        mp.start()
        // Line marks when known (row 7), else pace the lines by their length over the trimmed clip.
        Thread {
            while (_playing.value && media === mp) {
                val pos = runCatching { mp.currentPosition.toLong() }.getOrDefault(to)
                if (pos >= to) { finish(); break }
                _line.value = if (marks != null) Greeting.lineAtMarks(pos, marks)
                else Greeting.lineAt(pos - from, to - from).coerceAtMost(Greeting.DUA_LINES.size - 1)
                Thread.sleep(80)
            }
        }.apply { isDaemon = true }.start()
        true
    }.getOrElse { Log.w(TAG, "Dua file failed", it); finish(); false }

    /** Stops the dua now (button tapped again, or Welcome left). */
    @Synchronized
    fun stop() { if (_playing.value) finish() }

    @Synchronized
    private fun finish() {
        _line.value = Greeting.DUA_LINES.size
        _playing.value = false
        focus?.let { audio?.abandonAudioFocusRequest(it) }
        focus = null
        media?.runCatching { release() }
        media = null
        tts?.runCatching { shutdown() }
        tts = null
    }
}
