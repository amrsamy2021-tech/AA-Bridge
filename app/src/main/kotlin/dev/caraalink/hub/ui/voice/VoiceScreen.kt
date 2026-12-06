package dev.caraalink.hub.ui.voice

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringArrayResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.caraalink.R
import dev.caraalink.hub.core.HubNavigator
import dev.caraalink.hub.core.HubServices
import dev.caraalink.hub.core.VoiceSource
import dev.caraalink.hub.core.VoiceState
import dev.caraalink.hub.ui.LocalHubTicks
import dev.caraalink.hub.ui.theme.BackButton
import dev.caraalink.hub.ui.theme.Hub
import dev.caraalink.hub.ui.theme.HubGlass
import dev.caraalink.hub.ui.theme.HubIcon
import dev.caraalink.hub.ui.theme.HubPrimaryButton
import dev.caraalink.hub.ui.theme.Pill
import dev.caraalink.hub.ui.theme.glow
import dev.caraalink.hub.ui.theme.hubClickable
import dev.caraalink.hub.ui.theme.localDigits
import dev.caraalink.hub.ui.theme.rememberAmbientMotion
import dev.caraalink.hub.voice.VoiceAssistant
import dev.caraalink.hub.voice.VoiceOutcome
import kotlinx.coroutines.delay
import kotlin.math.PI
import kotlin.math.sin

/**
 * The voice assistant on the car (FEATURES-v3 F11, mockup 03-voice): a breathing orb that follows the mic level,
 * what was heard in big quotes, the answer card (or a yes/no question before sending a message) and example
 * commands to tap. Opening it starts listening; the answer closes it after a few seconds and goes where the
 * command asked (Android Auto for navigation, Parked for «فين ركنت»…). Keep the signature: HubRoot calls it.
 */
@Composable
fun VoiceScreen(nav: HubNavigator) {
    val voice = HubServices.voice
    val state by voice.state.collectAsState()
    val level by voice.level.collectAsState()
    val assistant = voice as? VoiceAssistant
    val ticking = LocalHubTicks.current

    LaunchedEffect(voice) { voice.listen() }
    val current by rememberUpdatedState(state)
    DisposableEffect(voice) {
        onDispose { if (current == VoiceState.Listening || (current as? VoiceState.Heard)?.final == false) voice.cancel() }
    }
    // After the answer: close and go where the command pointed.
    if (assistant != null && ticking) {
        val after by assistant.after.collectAsState()
        LaunchedEffect(state, after) {
            val then = after ?: return@LaunchedEffect
            if (state !is VoiceState.Done) return@LaunchedEffect
            delay(if (then == VoiceOutcome.After.Close) CLOSE_MS else GO_MS)
            assistant.consumeAfter()
            nav.back()
            when (then) {
                VoiceOutcome.After.Close -> Unit
                VoiceOutcome.After.AndroidAuto -> nav.openAndroidAuto()
                is VoiceOutcome.After.Open -> nav.go(then.screen)
            }
        }
    }

    Box(Modifier.fillMaxSize().testTag("hub_voice")) {
        BackButton({ voice.cancel(); nav.back() }, Modifier.align(Alignment.TopStart).padding(start = 22.dp, top = 20.dp))
        Pill(Modifier.align(Alignment.TopEnd).padding(end = 26.dp, top = 24.dp), accent = Hub.colors.go) {
            Text(stringResource(R.string.hub_voice_badge), style = Hub.type.label.copy(fontWeight = FontWeight.Bold), color = Hub.colors.textStrong)
        }
        Column(
            Modifier.fillMaxSize().padding(top = 56.dp, bottom = 26.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            VoiceOrb(state, level, onTap = { if (state == VoiceState.Listening) voice.cancel() else voice.listen() })
            Spacer(Modifier.height(6.dp))
            StatusLine(state)
            Spacer(Modifier.height(10.dp))
            HeardLine(state)
            Spacer(Modifier.weight(1f))
            ResultCard(state, voice, onClose = { voice.cancel(); nav.back() })
            Spacer(Modifier.weight(1f))
            Examples { phrase -> assistant?.runText(phrase) }
        }
    }
}

private const val CLOSE_MS = 3_500L
private const val GO_MS = 1_600L

/** The orb: a lit sphere in accent two with halo rings that swell with the mic level, and five sound bars. */
@Composable
private fun VoiceOrb(state: VoiceState, level: Float, onTap: () -> Unit) {
    val c = Hub.colors
    val listening = state == VoiceState.Listening || state is VoiceState.Heard && !state.final
    val motion = rememberAmbientMotion()
    val phase = if (motion && listening) {
        rememberInfiniteTransition(label = "orb").animateFloat(
            0f, 1f, infiniteRepeatable(tween(1400, easing = LinearEasing), RepeatMode.Restart), label = "orb",
        ).value
    } else 0.25f
    val swell by animateFloatAsState(if (listening) 0.35f + level * 0.65f else 0.2f, tween(120), label = "swell")
    val tint = when (state) {
        is VoiceState.Failed -> c.warn
        is VoiceState.Done -> c.go
        is VoiceState.Confirm -> c.warn
        else -> c.accent2
    }
    val label = stringResource(R.string.hub_voice_mic)
    Box(
        Modifier.size(280.dp).testTag("voice_orb").semantics { contentDescription = label }.hubClickable(onClick = onTap),
        contentAlignment = Alignment.Center,
    ) {
        Canvas(Modifier.fillMaxSize()) {
            val center = Offset(size.width / 2, size.height / 2)
            val core = size.minDimension * 0.36f
            // Halo rings.
            for (i in 0 until 3) {
                val r = core * (1.12f + 0.16f * i + 0.10f * swell * (i + 1))
                drawCircle(tint.copy(alpha = 0.16f - i * 0.04f), r, center)
            }
            drawCircle(
                Brush.radialGradient(
                    0f to lerp(tint, Color.White, 0.35f), 0.6f to tint, 1f to lerp(tint, Color.Black, 0.45f),
                    center = Offset(center.x - core * 0.35f, center.y - core * 0.45f), radius = core * 1.6f,
                ),
                core, center,
            )
            // Sound bars.
            val heights = floatArrayOf(0.35f, 0.7f, 1f, 0.7f, 0.35f)
            val gap = core * 0.22f
            heights.forEachIndexed { i, h ->
                val wave = if (listening) 0.55f + 0.45f * sin((phase * 2 * PI + i * 0.9).toFloat()) else 0.6f
                val half = core * 0.5f * h * (0.45f + 0.55f * wave * (0.4f + swell))
                val x = center.x + (i - 2) * gap
                drawLine(Color.White, Offset(x, center.y - half), Offset(x, center.y + half), core * 0.075f, StrokeCap.Round)
            }
        }
    }
}

@Composable
private fun StatusLine(state: VoiceState) {
    val text = when (state) {
        VoiceState.Listening, is VoiceState.Heard -> if (state is VoiceState.Heard && state.final) null else stringResource(R.string.hub_voice_listening)
        VoiceState.Idle -> stringResource(R.string.hub_voice_tap)
        else -> null
    }
    Text(text.orEmpty(), style = Hub.type.body.copy(fontWeight = FontWeight.Normal), color = Hub.colors.muted, modifier = Modifier.height(30.dp))
}

@Composable
private fun HeardLine(state: VoiceState) {
    val heard = when (state) {
        is VoiceState.Heard -> state.text
        is VoiceState.Done -> state.heard
        is VoiceState.Confirm -> state.heard
        else -> null
    }
    Text(
        heard?.let { stringResource(R.string.hub_voice_quoted, localDigits(it)) }.orEmpty(),
        style = Hub.type.headline.copy(fontSize = 58.sp).glow(Hub.colors.accent2.copy(alpha = 0.3f)),
        color = Hub.colors.textStrong, textAlign = TextAlign.Center, maxLines = 1, overflow = TextOverflow.Ellipsis,
        modifier = Modifier.padding(horizontal = 60.dp).testTag("voice_heard"),
    )
}

/** The answer (green), a question with ابعت / لأ (amber), or why it failed (amber, «جرّب تاني»). */
@Composable
private fun ResultCard(state: VoiceState, voice: VoiceSource, onClose: () -> Unit) {
    val c = Hub.colors
    val (hot, text) = when (state) {
        is VoiceState.Done -> c.go to state.reply
        is VoiceState.Confirm -> c.warn to state.question
        is VoiceState.Failed -> c.warn to state.reason
        else -> return Spacer(Modifier.height(96.dp))
    }
    HubGlass(Modifier.widthIn(min = 620.dp, max = 980.dp).heightIn(min = 96.dp).testTag("voice_result"), hot = hot, contentAlignment = Alignment.Center) {
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 26.dp, vertical = 16.dp),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(18.dp),
        ) {
            Text(
                localDigits(text), style = Hub.type.heading, color = c.textStrong, maxLines = 3, overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            when (state) {
                is VoiceState.Confirm -> {
                    HubPrimaryButton({ voice.answer(true) }, c.go, Modifier.testTag("voice_yes"), sheen = false) {
                        Text(stringResource(R.string.hub_voice_send), style = Hub.type.body.copy(fontWeight = FontWeight.ExtraBold), color = Color.White)
                    }
                    SmallButton(stringResource(R.string.hub_voice_dont), "voice_no") { voice.answer(false) }
                }
                is VoiceState.Failed -> SmallButton(stringResource(R.string.hub_voice_retry), "voice_retry") { voice.listen() }
                else -> SmallButton(stringResource(R.string.hub_voice_cancel), "voice_close", onClose)
            }
        }
    }
}

@Composable
internal fun SmallButton(text: String, tag: String, onClick: () -> Unit) {
    HubGlass(Modifier.heightIn(min = 64.dp).widthIn(min = 96.dp).testTag(tag), onClick = onClick, radius = 32.dp, contentAlignment = Alignment.Center) {
        Text(text, style = Hub.type.body.copy(fontWeight = FontWeight.Bold), color = Hub.colors.textStrong, modifier = Modifier.padding(horizontal = 22.dp))
    }
}

/** Example commands as glass chips; a tap runs one as if it were said. */
@Composable
private fun Examples(onPick: (String) -> Unit) {
    Row(Modifier.padding(horizontal = 24.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        stringArrayResource(R.array.hub_voice_examples).forEach { phrase ->
            HubGlass(Modifier.heightIn(min = 56.dp).testTag("voice_example"), onClick = { onPick(phrase) }, radius = 28.dp, contentAlignment = Alignment.Center) {
                Text(
                    stringResource(R.string.hub_voice_quoted, phrase), style = Hub.type.label.copy(fontWeight = FontWeight.Bold),
                    color = Hub.colors.text, modifier = Modifier.padding(horizontal = 18.dp),
                )
            }
        }
    }
}

/** The round mic button for status bars and the Android Auto chrome: opens the voice screen. Hidden when off. */
@Composable
fun VoiceMicButton(onClick: () -> Unit, modifier: Modifier = Modifier, size: androidx.compose.ui.unit.Dp = 44.dp) {
    val label = stringResource(R.string.hub_voice_mic)
    HubGlass(
        modifier.size(size).testTag("voice_mic").semantics { contentDescription = label },
        onClick = onClick, hot = Hub.colors.accent2, radius = size / 2, contentAlignment = Alignment.Center,
    ) { HubIcon(VoiceIcons.Mic, tint = Hub.colors.textStrong, size = size * 0.5f) }
}
