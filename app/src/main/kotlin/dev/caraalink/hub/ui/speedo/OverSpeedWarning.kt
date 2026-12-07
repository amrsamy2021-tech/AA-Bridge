package dev.caraalink.hub.ui.speedo

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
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
import androidx.compose.foundation.layout.widthIn
import androidx.preference.PreferenceManager
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.AbsoluteAlignment
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.caraalink.R
import dev.caraalink.hub.alerts.AlertMute
import dev.caraalink.hub.ui.road.ActiveLimit
import dev.caraalink.hub.ui.road.keepToMyLimit
import dev.caraalink.hub.ui.LocalHubTicks
import dev.caraalink.hub.ui.theme.Hub
import dev.caraalink.hub.ui.theme.OnDarkSurface
import dev.caraalink.hub.ui.theme.HubGlass
import dev.caraalink.hub.ui.theme.localDigits
import dev.caraalink.hub.ui.theme.tightLine
import kotlin.math.roundToInt
import kotlinx.coroutines.delay

/** Test hook: a fake [OverSpeedSound]; null = the real [SoundPoolOverSpeedSound]. */
val LocalOverSpeedSound = staticCompositionLocalOf<OverSpeedSound?> { null }

/** Test hook: the mute state the warning reads and writes; the app uses the process-wide one. */
val LocalAlertMute = staticCompositionLocalOf { AlertMute.shared }

/**
 * Over-speed warning over any Hub or Android Auto screen (PLAN §8 row 22). Draw it last, on top, in a Box that
 * fills the screen. [sound] = the phone's "Alert sound" switch.
 *
 * Car test 4 added three answers next to «تمام»: «التزم بحدّي» (keep to the driver's own limit instead of the
 * road's), «سكوت ٣٠ ث» (quiet for 30 s, then it rings again if still over) and «طوارئ» (every alert off until the
 * red strip is tapped or the drive ends). The strip and the snooze countdown are drawn here too, so they show over
 * every screen and over Android Auto.
 */
@Composable
fun BoxScope.OverSpeedWarning(speedKmh: Float, limit: ActiveLimit, hasFix: Boolean, sound: Boolean) {
    val mute = LocalAlertMute.current
    val muted by mute.state.collectAsState()
    val snoozeLeft = rememberSnoozeLeftSec(mute, muted)
    val state = remember { OverSpeed() }
    // A tap bumps [ack]; reading it here recomposes after acknowledge() so the banner goes away.
    val ack = remember { mutableIntStateOf(0) }
    val phase = ack.intValue.let { state.update(speedKmh, limit.kmh, hasFix) }
    val quiet = muted.emergency || snoozeLeft > 0

    val ctx = LocalContext.current
    val injected = LocalOverSpeedSound.current
    val player = injected ?: remember { SoundPoolOverSpeedSound.shared(ctx) }
    // Screenshot tests run with ticks off and no injected player: no endless tone loop there.
    val ringing = phase == OverSpeed.Phase.ALERT && !quiet && sound && (LocalHubTicks.current || injected != null)
    // The player repeats the tone on its own thread; the screen only says when to start and stop.
    DisposableEffect(ringing) {
        if (ringing) player.start()
        onDispose { player.stop() }
    }

    when {
        muted.emergency -> EmergencyStrip { mute.setEmergency(false) }
        snoozeLeft > 0 -> SnoozeChip(snoozeLeft)
        phase == OverSpeed.Phase.NONE -> Unit
        phase == OverSpeed.Phase.ACKED -> Box(
            Modifier.matchParentSize().border(6.dp, Hub.colors.hot.copy(alpha = 0.75f)).testTag("overspeed_edge"),
        )
        else -> {
            val glow = if (LocalHubTicks.current) {
                val pulse by rememberInfiniteTransition(label = "overspeed").animateFloat(
                    0.45f, 0.95f, infiniteRepeatable(tween(700, easing = LinearEasing), RepeatMode.Reverse), label = "glow",
                )
                pulse
            } else 0.8f
            val prefs = remember(ctx) { PreferenceManager.getDefaultSharedPreferences(ctx) }
            OverSpeedGlow(glow)
            OverSpeedBanner(
                speedKmh, limit,
                onOk = { state.acknowledge(); ack.intValue++ },
                onMyLimit = { keepToMyLimit(prefs) },
                onSnooze = { mute.snoozeOverSpeed() },
                onEmergency = { mute.setEmergency(true) },
            )
        }
    }
}

/** Seconds left of the over-speed snooze, recomposing each second while it runs and once when it ends. */
@Composable
private fun rememberSnoozeLeftSec(mute: AlertMute, muted: AlertMute.State): Int {
    var tick by remember { mutableLongStateOf(0L) }
    val left = tick.let { muted.snoozeLeftSec(mute.nowMs()) }
    LaunchedEffect(muted.overSpeedSnoozeUntilMs, tick) {
        if (left > 0) { delay(1_000); tick++ }
    }
    return left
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

/**
 * "تخطيت السرعة": current speed, the limit, and four answers. A dark alert card in every look. «التزم بحدّي» shows
 * only while the limit is the road's own and differs from the driver's.
 */
@Composable
private fun BoxScope.OverSpeedBanner(
    speedKmh: Float,
    limit: ActiveLimit,
    onOk: () -> Unit,
    onMyLimit: () -> Unit,
    onSnooze: () -> Unit,
    onEmergency: () -> Unit,
) = OnDarkSurface {
    val c = Hub.colors
    HubGlass(
        // Near-opaque backing so the screen behind (e.g. the big gauge numerals) doesn't show through the glass.
        Modifier.align(Alignment.Center).width(860.dp)
            .background(Color(0xF00B0F14), RoundedCornerShape(34.dp))
            // Swallow taps on the whole card so they don't fall through to the Android Auto map under it (WS3).
            .pointerInput(Unit) { detectTapGestures { } }
            .testTag("overspeed_banner"),
        hot = c.hot, radius = 34.dp,
    ) {
        Column(
            Modifier.fillMaxWidth().padding(horizontal = 32.dp, vertical = 24.dp),
            horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp),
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
                stringResource(
                    if (limit.fromRoad) R.string.hub_overspeed_limit_road else R.string.hub_overspeed_limit,
                    localDigits(limit.kmh.toString()),
                ),
                style = Hub.type.heading, color = c.text,
            )
            Row(
                Modifier.padding(top = 10.dp).fillMaxWidth().height(96.dp),
                horizontalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                if (limit.fromRoad && limit.mineKmh != limit.kmh) {
                    AnswerButton(
                        stringResource(R.string.hub_overspeed_my_limit, localDigits(limit.mineKmh.toString())),
                        stringResource(R.string.hub_overspeed_my_limit_sub), Color.White.copy(alpha = 0.10f),
                        "overspeed_my_limit", Modifier.weight(1.25f), onMyLimit,
                    )
                }
                AnswerButton(
                    stringResource(R.string.hub_overspeed_snooze, localDigits((AlertMute.SNOOZE_MS / 1000).toString())),
                    stringResource(R.string.hub_overspeed_snooze_sub),
                    Color.White.copy(alpha = 0.10f), "overspeed_snooze", Modifier.weight(1f), onSnooze,
                )
                AnswerButton(stringResource(R.string.hub_overspeed_ok), null, c.go.copy(alpha = 0.9f), "overspeed_ok", Modifier.weight(1f), onOk)
                AnswerButton(
                    stringResource(R.string.hub_overspeed_emergency), stringResource(R.string.hub_overspeed_emergency_sub),
                    c.hot, "overspeed_emergency", Modifier.weight(1f), onEmergency,
                )
            }
        }
    }
}

/** One big answer on the over-speed card: a word and, under it, what it does. */
@Composable
private fun AnswerButton(text: String, sub: String?, fill: Color, tag: String, modifier: Modifier, onClick: () -> Unit) {
    Column(
        modifier.fillMaxHeight().clip(RoundedCornerShape(22.dp)).background(fill)
            .clickable(remember { MutableInteractionSource() }, null, role = Role.Button, onClick = onClick)
            .padding(horizontal = 8.dp).testTag(tag),
        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center,
    ) {
        Text(text, color = Color.White, style = Hub.type.heading.copy(fontWeight = FontWeight.ExtraBold), maxLines = 1)
        if (sub != null) Text(sub, color = Color.White.copy(alpha = 0.75f), style = Hub.type.label, maxLines = 1)
    }
}

/** «صامت ٠:٢٤» at the top while the over-speed snooze runs. */
@Composable
private fun BoxScope.SnoozeChip(secondsLeft: Int) = OnDarkSurface {
    val amber = Color(0xFFF5A623)
    Pill(
        stringResource(R.string.hub_overspeed_snoozed, localDigits("0:%02d".format(secondsLeft))), amber,
        Modifier.align(Alignment.TopCenter).padding(top = 18.dp).testTag("overspeed_snoozed"), onClick = null,
    )
}

/** «طوارئ · التنبيهات مقفولة»: every alert is off; a tap turns them back on. */
@Composable
private fun BoxScope.EmergencyStrip(onOff: () -> Unit) = OnDarkSurface {
    Pill(
        stringResource(R.string.hub_alerts_emergency_on), Hub.colors.hot,
        Modifier.align(Alignment.TopCenter).padding(top = 18.dp).testTag("alerts_emergency"), onClick = onOff,
    )
}

@Composable
private fun Pill(text: String, color: Color, modifier: Modifier, onClick: (() -> Unit)?, height: Dp = 64.dp) {
    var m = modifier.height(height).widthIn(min = 220.dp).clip(RoundedCornerShape(height / 2))
        .background(Color(0xF00B0F14)).border(2.dp, color.copy(alpha = 0.8f), RoundedCornerShape(height / 2))
    if (onClick != null) m = m.clickable(remember { MutableInteractionSource() }, null, role = Role.Button, onClick = onClick)
    Box(m.padding(horizontal = 28.dp), contentAlignment = Alignment.Center) {
        Text(text, color = color, style = Hub.type.heading.copy(fontWeight = FontWeight.ExtraBold), maxLines = 1)
    }
}
