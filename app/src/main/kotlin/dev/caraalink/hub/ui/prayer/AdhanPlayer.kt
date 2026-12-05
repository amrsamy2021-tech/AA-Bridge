package dev.caraalink.hub.ui.prayer

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.media.MediaPlayer
import android.media.RingtoneManager
import android.util.Log
import androidx.preference.PreferenceManager
import dev.caraalink.R
import dev.caraalink.hub.calc.AdhanPrefs
import dev.caraalink.hub.calc.AdhanPrefs.Voice
import dev.caraalink.hub.core.PrayerName
import java.io.File
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * The adhan (PLAN §8 rows 9 and 10). When a prayer comes (and `adhan_enabled` is on), plays that prayer's
 * voice: Refaat or Menshawy (shipped in the app, or the user's file), a short tone, or nothing. After a
 * recorded adhan, Sheikh al-Sha'rawi's dua follows when `hub_adhan_dua_after` is on. Media audio with
 * transient focus: music pauses and resumes when it is all over. [preview] plays one voice from the car.
 */
object AdhanPlayer {
    private const val TAG = "AdhanPlayer"

    private sealed interface Clip
    private data class Raw(val id: Int) : Clip
    private data class Path(val path: String) : Clip
    private data object Tone : Clip

    private val _previewing = MutableStateFlow<Voice?>(null)
    /** The voice being previewed from the Prayer screen, if any. */
    val previewing: StateFlow<Voice?> = _previewing.asStateFlow()

    private var player: MediaPlayer? = null
    private var focus: AudioFocusRequest? = null
    private var audio: AudioManager? = null

    private val attrs = AudioAttributes.Builder()
        .setUsage(AudioAttributes.USAGE_MEDIA)
        .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
        .build()

    /** The adhan for [prayer], with the dua after it when on. A running adhan is not restarted. */
    @Synchronized
    fun play(context: Context, prayer: PrayerName) {
        if (player != null && _previewing.value == null) return
        stopLocked()
        val ctx = context.applicationContext
        val v = AdhanPrefs.read(PreferenceManager.getDefaultSharedPreferences(ctx))
        val voice = v.voice(prayer)
        val first = clipFor(voice, v) ?: return
        val queue = buildList {
            add(first)
            if (voice.recorded && v.duaAfter) add(v.duaFile.readable()?.let(::Path) ?: Raw(R.raw.hub_adhan_dua_sharawi))
        }
        start(ctx, queue)
    }

    /** Plays [voice] alone (no dua); tapping the same voice again stops it. */
    @Synchronized
    fun preview(context: Context, voice: Voice) {
        val same = _previewing.value == voice
        stopLocked()
        if (same || voice == Voice.OFF) return
        val ctx = context.applicationContext
        val clip = clipFor(voice, AdhanPrefs.read(PreferenceManager.getDefaultSharedPreferences(ctx))) ?: return
        _previewing.value = voice
        start(ctx, listOf(clip))
    }

    @Synchronized
    fun stop() = stopLocked()

    private fun clipFor(voice: Voice, v: AdhanPrefs.Values): Clip? = when (voice) {
        Voice.OFF -> null
        Voice.BEEP -> Tone
        Voice.REFAAT -> v.fileRefaat.readable()?.let(::Path) ?: Raw(R.raw.hub_adhan_refaat)
        Voice.MENSHAWY -> v.fileMenshawy.readable()?.let(::Path) ?: Raw(R.raw.hub_adhan_menshawy)
    }

    private fun String.readable(): String? = takeIf { it.isNotBlank() && File(it).canRead() }

    private fun start(ctx: Context, queue: List<Clip>) {
        val am = ctx.getSystemService(AudioManager::class.java) ?: return
        audio = am
        val req = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT)
            .setAudioAttributes(attrs).setOnAudioFocusChangeListener { }.build()
        focus = req
        am.requestAudioFocus(req)
        next(ctx, queue)
    }

    /** Plays the head of [queue], then the rest; a clip that fails is skipped. */
    private fun next(ctx: Context, queue: List<Clip>) {
        val clip = queue.firstOrNull() ?: run { stopLocked(); return }
        val mp = MediaPlayer()
        player = mp
        runCatching {
            mp.setAudioAttributes(attrs)
            when (clip) {
                is Raw -> ctx.resources.openRawResourceFd(clip.id).use { mp.setDataSource(it.fileDescriptor, it.startOffset, it.length) }
                is Path -> mp.setDataSource(clip.path)
                Tone -> mp.setDataSource(ctx, RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION)!!)
            }
            mp.setOnCompletionListener { synchronized(this) { if (player === mp) { mp.release(); player = null; next(ctx, queue.drop(1)) } } }
            mp.setOnErrorListener { _, _, _ -> synchronized(this) { if (player === mp) { mp.release(); player = null; next(ctx, queue.drop(1)) } }; true }
            mp.prepare()
            mp.start()
        }.onFailure {
            Log.w(TAG, "Adhan clip failed: $clip", it)
            mp.runCatching { release() }
            player = null
            next(ctx, queue.drop(1))
        }
    }

    private fun stopLocked() {
        player?.runCatching { release() }
        player = null
        focus?.let { f -> audio?.abandonAudioFocusRequest(f) }
        focus = null
        _previewing.value = null
    }
}
