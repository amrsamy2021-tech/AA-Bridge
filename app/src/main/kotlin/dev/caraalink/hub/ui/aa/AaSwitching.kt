package dev.caraalink.hub.ui.aa

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.caraalink.R
import dev.caraalink.hub.ui.LocalHubTicks
import dev.caraalink.hub.ui.theme.Hub
import dev.caraalink.hub.ui.theme.HubGlass
import kotlinx.coroutines.delay

/**
 * "Switching…" over the car screen while a bar <-> split switch restarts Android Auto, instead of a frozen
 * or black picture (PLAN §8 row 26). Shown while [AaSwitch] is busy; it eats taps so nobody taps a dead frame.
 */
@Composable
fun AaSwitchingOverlay() {
    val since by AaSwitch.busySince.collectAsState()
    if (since == AaSwitch.IDLE) return
    // Never stuck: hide after the longest a switch may take, even if no frame ever came.
    if (LocalHubTicks.current) {
        LaunchedEffect(since) {
            delay(AaSwitch.OVERLAY_MAX_MS)
            if (AaSwitch.busySince.value == since) AaSwitch.done()
        }
    }
    AaSwitchingCard()
}

@Composable
internal fun AaSwitchingCard() {
    Box(
        Modifier.fillMaxSize().testTag(TAG_SWITCHING)
            .background(Color.Black.copy(alpha = 0.72f))
            .pointerInput(Unit) { awaitPointerEventScope { while (true) awaitPointerEvent().changes.forEach { it.consume() } } },
        contentAlignment = Alignment.Center,
    ) {
        HubGlass(radius = 28.dp) {
            Row(
                Modifier.padding(horizontal = 32.dp, vertical = 22.dp),
                horizontalArrangement = Arrangement.spacedBy(18.dp), verticalAlignment = Alignment.CenterVertically,
            ) {
                Spinner()
                Text(
                    stringResource(R.string.hub_aa_switching),
                    style = Hub.type.body.copy(fontSize = 28.sp, fontWeight = FontWeight.SemiBold),
                    color = Hub.colors.textStrong,
                )
            }
        }
    }
}

@Composable
private fun Spinner() {
    val accent = Hub.colors.accent1
    val track = Hub.colors.textStrong.copy(alpha = 0.15f)
    // Still in tests (ticking off), so screenshots and idle checks don't wait on an endless animation.
    val turn = if (LocalHubTicks.current) {
        rememberInfiniteTransition(label = "switching").animateFloat(
            0f, 360f, infiniteRepeatable(tween(900, easing = LinearEasing), RepeatMode.Restart), label = "turn",
        ).value
    } else {
        0f
    }
    Canvas(Modifier.size(40.dp)) {
        val w = 5.dp.toPx()
        drawArc(track, 0f, 360f, false, style = Stroke(w))
        drawArc(accent, turn - 90f, 100f, false, style = Stroke(w, cap = StrokeCap.Round))
    }
}

const val TAG_SWITCHING = "aa_switching"
