package dev.caraalink.hub.audio.eq

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.SharedPreferences
import android.media.audiofx.AudioEffect
import android.os.Build
import android.os.SystemClock
import android.util.Log
import androidx.preference.PreferenceManager
import dev.caraalink.hub.core.HubServices
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

/**
 * Runs the car equalizer (PLAN §8 row 28) for as long as the car link is up: [start] from the link service,
 * [stop] when it ends. Reads [EqPrefs] (live, so car and phone edits apply at once), follows the drive speed
 * for speed volume, and keeps one [EqEffect] per session that [EqTargets] picks:
 *  - the AA audio track we decode ourselves ([attachTrack], from AaAudioPlayer),
 *  - else the whole output mix (session 0), which most phones allow,
 *  - else each music app that announces its session (ACTION_OPEN_AUDIO_EFFECT_CONTROL_SESSION).
 */
object HubEq {
    private const val TAG = "HubEq"
    private const val SPEED_TICK_MS = 500L

    /** For the UI: where the EQ is applied now; [Target.NONE] while running = nothing to apply to yet (shows a hint). */
    enum class Target { NONE, AA_AUDIO, ALL_AUDIO, PLAYERS }
    data class Status(val running: Boolean = false, val target: Target = Target.NONE, val surround: Boolean = true)

    private val _status = MutableStateFlow(Status())
    val status: StateFlow<Status> = _status.asStateFlow()

    private var prefs: SharedPreferences? = null
    private var appContext: Context? = null
    private var scope: CoroutineScope? = null
    private var settings = EqSettings()
    private val glide = SpeedBoostGlide()
    private var speedDb = 0f

    private var aaTrack: Int? = null
    private val playerSessions = linkedSetOf<Int>()
    /** Null = not tried yet; false = the phone refused session 0. */
    private var globalAllowed: Boolean? = null
    private val effects = mutableMapOf<Int, EqEffect>()

    private val prefListener = SharedPreferences.OnSharedPreferenceChangeListener { p, key ->
        if (key == null || key in EqPrefs.KEYS) {
            synchronized(this) { settings = EqPrefs.read(p) }
            reconcile()
        }
    }

    private val sessionReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            val session = intent.getIntExtra(AudioEffect.EXTRA_AUDIO_SESSION, AudioEffect.ERROR)
            if (session <= 0) return
            synchronized(this@HubEq) {
                if (intent.action == AudioEffect.ACTION_OPEN_AUDIO_EFFECT_CONTROL_SESSION) playerSessions += session
                else playerSessions -= session
            }
            Log.i(TAG, "${intent.action?.substringAfterLast('_')} session $session from ${intent.getStringExtra(AudioEffect.EXTRA_PACKAGE_NAME)}")
            reconcile()
        }
    }

    @Synchronized
    fun start(context: Context) {
        if (scope != null) return
        val ctx = context.applicationContext
        appContext = ctx
        val p = PreferenceManager.getDefaultSharedPreferences(ctx)
        prefs = p
        settings = EqPrefs.read(p)
        p.registerOnSharedPreferenceChangeListener(prefListener)
        registerSessionReceiver(ctx)
        scope = CoroutineScope(SupervisorJob() + Dispatchers.Default).also { it.followSpeed() }
        Log.i(TAG, "start: $settings")
        reconcile()
    }

    @Synchronized
    fun stop() {
        scope?.cancel()
        scope = null
        prefs?.unregisterOnSharedPreferenceChangeListener(prefListener)
        prefs = null
        appContext?.let { ctx -> runCatching { ctx.unregisterReceiver(sessionReceiver) } }
        appContext = null
        effects.values.forEach { it.release() }
        effects.clear()
        playerSessions.clear()
        aaTrack = null
        globalAllowed = null
        _status.value = Status()
        Log.i(TAG, "stop")
    }

    /** AaAudioPlayer built a new AudioTrack. */
    fun attachTrack(session: Int) {
        synchronized(this) { aaTrack = session }
        reconcile()
    }

    /** AaAudioPlayer is releasing [session]'s track. */
    fun detachTrack(session: Int) {
        synchronized(this) { if (aaTrack == session) aaTrack = null }
        reconcile()
    }

    /** Re-points the effects at [EqTargets.choose]'s sessions and applies the current plan to each. */
    @Synchronized
    private fun reconcile() {
        if (scope == null) return
        var targets = EqTargets.choose(aaTrack, globalAllowed != false, playerSessions)
        if (EqTargets.GLOBAL in targets && EqTargets.GLOBAL !in effects) {
            val global = EqEffect.create(EqTargets.GLOBAL)
            globalAllowed = global != null
            global?.let { effects[EqTargets.GLOBAL] = it }
            if (global == null) targets = EqTargets.choose(aaTrack, false, playerSessions)
        }
        (effects.keys - targets).forEach { effects.remove(it)?.release() }
        targets.filter { it !in effects }.forEach { s -> EqEffect.create(s)?.let { effects[s] = it } }

        val plan = EqMath.plan(settings, speedDb)
        effects.values.forEach { it.apply(plan) }
        _status.value = Status(
            running = true,
            target = when {
                effects.isEmpty() -> Target.NONE
                aaTrack != null && aaTrack in effects -> Target.AA_AUDIO
                EqTargets.GLOBAL in effects -> Target.ALL_AUDIO
                else -> Target.PLAYERS
            },
            surround = effects.values.all { it.hasSurround },
        )
    }

    /** Speed volume: glides toward the boost for the current speed, re-applying only when it moved. */
    private fun CoroutineScope.followSpeed(): Job = launch {
        while (isActive && !HubServices.installed) delay(2_000)
        var last = SystemClock.elapsedRealtime()
        while (isActive) {
            delay(SPEED_TICK_MS)
            val now = SystemClock.elapsedRealtime()
            val target = EqMath.speedBoostDb(HubServices.drive.state.value.speedKmh)
            val next = glide.next(target, now - last)
            last = now
            if (next != speedDb) {
                synchronized(this@HubEq) { speedDb = next }
                if (settings.on && settings.speedVolume) reconcile()
            }
        }
    }

    private fun registerSessionReceiver(ctx: Context) {
        val filter = IntentFilter(AudioEffect.ACTION_OPEN_AUDIO_EFFECT_CONTROL_SESSION).apply {
            addAction(AudioEffect.ACTION_CLOSE_AUDIO_EFFECT_CONTROL_SESSION)
        }
        // Music apps send these to everyone, so the receiver has to be exported.
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ctx.registerReceiver(sessionReceiver, filter, Context.RECEIVER_EXPORTED)
        } else {
            @Suppress("UnspecifiedRegisterReceiverFlag")
            ctx.registerReceiver(sessionReceiver, filter)
        }
    }
}
