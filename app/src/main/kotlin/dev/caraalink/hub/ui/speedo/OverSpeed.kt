package dev.caraalink.hub.ui.speedo

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.media.SoundPool
import android.util.Log
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.AbsoluteAlignment
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.caraalink.R
import dev.caraalink.hub.ui.LocalHubTicks
import dev.caraalink.hub.ui.theme.Hub
import dev.caraalink.hub.ui.theme.HubGlass
import dev.caraalink.hub.ui.theme.localDigits
import dev.caraalink.hub.ui.theme.tightLine
import kotlinx.coroutines.delay
import kotlin.math.roundToInt

/**
 * Over-speed warning state (PLAN §8 row 22). Above the limit: [Phase.ALERT] (glow, banner, repeating tone) until
 * the driver taps "تمام"; then [Phase.ACKED] (thin red edge only) while still over. Re-arms only once the speed
 * drops [rearmBelowKmh] under the limit, like the drive engine's SpeedAlert.
 */
class OverSpeed(private val rearmBelowKmh: Float = 5f) {
    enum class Phase { NONE, ALERT, ACKED }

    var phase = Phase.NONE
        private set
    private var acked = false

    fun update(speedKmh: Float, limitKmh: Int, hasFix: Boolean = true): Phase {
        if (!hasFix) { phase = Phase.NONE; return phase }
        if (speedKmh <= limitKmh - rearmBelowKmh) acked = false
        phase = when {
            speedKmh <= limitKmh -> Phase.NONE
            acked -> Phase.ACKED
            else -> Phase.ALERT
        }
        return phase
    }

    /** The driver tapped "تمام": silence and hide the banner for this excursion. */
    fun acknowledge() {
        if (phase == Phase.ALERT) { acked = true; phase = Phase.ACKED }
    }
}

/** Plays the warning tone; swapped for a fake in tests. */
interface OverSpeedSound {
    /** Takes transient audio focus (music ducks) for the whole alert. */
    fun begin()
    fun beep()
    fun end()
}

val LocalOverSpeedSound = staticCompositionLocalOf<OverSpeedSound?> { null }

/**
 * The bundled alert sound (res/raw/hub_overspeed_beep) through SoundPool, so it reaches the car speakers
 * (PLAN §8 row 22 follow-up: the ToneGenerator stayed silent over the car link). Asks for transient may-duck focus
 * as navigation guidance; if that is refused (e.g. Android Auto holds focus) it plays anyway, as media. Every
 * attempt is logged under "HubOverSpeed".
 */
class ToneOverSpeedSound private constructor(context: Context) : OverSpeedSound {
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
            // Navigation guidance when we hold focus (ducks the music); otherwise media, which always plays.
            val first = if (focusGranted) nav else media
            val second = if (focusGranted) media else nav
            var used = first
            var stream = first?.play() ?: 0
            if (stream == 0) { used = second; stream = second?.play() ?: 0 }
            Log.i(TAG, "beep: ${if (stream != 0) "playing" else "NOT played (not loaded yet?)"} via ${used?.name} stream=$stream")
        }.onFailure { Log.w(TAG, "beep failed: ${it.message}", it) }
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
        @Volatile private var shared: ToneOverSpeedSound? = null

        /** One player per process: Hub and Android Auto screens share it, and its SoundPools stay loaded. */
        fun shared(context: Context): ToneOverSpeedSound =
            shared ?: synchronized(this) { shared ?: ToneOverSpeedSound(context.applicationContext).also { shared = it } }
    }
}

/** Seconds between warning tones. */
const val OVERSPEED_BEEP_MS = 2_000L

/**
 * Over-speed warning over any Hub or Android Auto screen (PLAN §8 row 22). Draw it last, on top, in a Box that
 * fills the screen. [sound] = the phone's "Alert sound" switch.
 */
@Composable
fun BoxScope.OverSpeedWarning(speedKmh: Float, limitKmh: Int, hasFix: Boolean, sound: Boolean) {
    val state = remember { OverSpeed() }
    // A tap bumps [ack]; reading it here recomposes after acknowledge() so the banner goes away.
    val ack = remember { mutableIntStateOf(0) }
    val phase = ack.intValue.let { state.update(speedKmh, limitKmh, hasFix) }

    val ctx = LocalContext.current
    val injected = LocalOverSpeedSound.current
    val player = injected ?: remember { ToneOverSpeedSound.shared(ctx) }
    // Screenshot tests run with ticks off and no injected player: no endless tone loop there.
    val ringing = phase == OverSpeed.Phase.ALERT && sound && (LocalHubTicks.current || injected != null)
    LaunchedEffect(ringing) {
        if (!ringing) return@LaunchedEffect
        player.begin()
        try {
            while (true) { player.beep(); delay(OVERSPEED_BEEP_MS) }
        } finally { player.end() }
    }
    DisposableEffect(Unit) { onDispose { player.end() } }

    when (phase) {
        OverSpeed.Phase.NONE -> Unit
        OverSpeed.Phase.ACKED -> Box(
            Modifier.matchParentSize().border(6.dp, Hub.colors.hot.copy(alpha = 0.75f)).testTag("overspeed_edge"),
        )
        OverSpeed.Phase.ALERT -> {
            val glow = if (LocalHubTicks.current) {
                val pulse by rememberInfiniteTransition(label = "overspeed").animateFloat(
                    0.45f, 0.95f, infiniteRepeatable(tween(700, easing = LinearEasing), RepeatMode.Reverse), label = "glow",
                )
                pulse
            } else 0.8f
            OverSpeedGlow(glow)
            OverSpeedBanner(speedKmh, limitKmh) { state.acknowledge(); ack.intValue++ }
        }
    }
}

/** Red glow along all four edges at [alpha]. */
@Composable
private fun BoxScope.OverSpeedGlow(alpha: Float) {
    val red = Hub.colors.hot.copy(alpha = alpha)
    val w = 90.dp
    Box(Modifier.matchParentSize().testTag("overspeed_glow")) {
        Box(Modifier.align(Alignment.TopCenter).fillMaxWidth().height(w).background(Brush.verticalGradient(listOf(red, Color.Transparent))))
        Box(Modifier.align(Alignment.BottomCenter).fillMaxWidth().height(w).background(Brush.verticalGradient(listOf(Color.Transparent, red))))
        Box(Modifier.align(AbsoluteAlignment.CenterLeft).width(w).fillMaxHeight().background(Brush.horizontalGradient(listOf(red, Color.Transparent))))
        Box(Modifier.align(AbsoluteAlignment.CenterRight).width(w).fillMaxHeight().background(Brush.horizontalGradient(listOf(Color.Transparent, red))))
        Box(Modifier.matchParentSize().border(4.dp, red))
    }
}

/** "تخطيت السرعة": current speed, the limit, and a big "تمام" that silences it. */
@Composable
private fun BoxScope.OverSpeedBanner(speedKmh: Float, limitKmh: Int, onOk: () -> Unit) {
    val c = Hub.colors
    HubGlass(
        // Near-opaque backing so the screen behind (e.g. the big gauge numerals) doesn't show through the glass.
        Modifier.align(Alignment.Center).width(620.dp)
            .background(Color(0xF00B0F14), RoundedCornerShape(34.dp))
            // Swallow taps on the whole card so they don't fall through to the Android Auto map under it (WS3).
            .pointerInput(Unit) { detectTapGestures { } }
            .testTag("overspeed_banner"),
        hot = c.hot, radius = 34.dp,
    ) {
        Column(
            Modifier.fillMaxWidth().padding(horizontal = 36.dp, vertical = 26.dp),
            horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Text(
                stringResource(R.string.hub_overspeed_title), color = c.hot,
                style = Hub.type.title.copy(fontWeight = FontWeight.ExtraBold),
            )
            Row(verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    localDigits(speedKmh.roundToInt().toString()), color = Color.White,
                    style = Hub.type.number.copy(fontSize = 96.sp, lineHeight = 100.sp),
                    modifier = Modifier.tightLine(104.dp).testTag("overspeed_speed"),
                )
                Text(stringResource(R.string.hub_kmh_unit), style = Hub.type.heading, color = c.label, modifier = Modifier.padding(bottom = 14.dp))
            }
            Text(
                stringResource(R.string.hub_overspeed_limit, localDigits(limitKmh.toString())),
                style = Hub.type.heading, color = c.text,
            )
            Box(
                Modifier.padding(top = 8.dp).fillMaxWidth().height(84.dp).clip(RoundedCornerShape(24.dp)).background(c.hot)
                    .clickable(remember { MutableInteractionSource() }, null, role = Role.Button, onClick = onOk)
                    .testTag("overspeed_ok"),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    stringResource(R.string.hub_overspeed_ok), color = Color.White,
                    style = Hub.type.title.copy(fontWeight = FontWeight.ExtraBold),
                )
            }
        }
    }
}
