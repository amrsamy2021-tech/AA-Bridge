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
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.caraalink.R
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
    val player = injected ?: remember { SoundPoolOverSpeedSound.shared(ctx) }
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

/** "تخطيت السرعة": current speed, the limit, and a big "تمام" that silences it. A dark alert card in every look. */
@Composable
private fun BoxScope.OverSpeedBanner(speedKmh: Float, limitKmh: Int, onOk: () -> Unit) = OnDarkSurface {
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
