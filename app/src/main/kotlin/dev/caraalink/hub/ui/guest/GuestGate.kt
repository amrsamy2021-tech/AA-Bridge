package dev.caraalink.hub.ui.guest

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import dev.caraalink.R
import dev.caraalink.hub.core.HubNavigator
import dev.caraalink.hub.core.HubScreen
import dev.caraalink.hub.guest.GuestMode
import dev.caraalink.hub.guest.GuestPin
import dev.caraalink.hub.guest.GuestPolicy
import dev.caraalink.hub.guest.GuestUnlock
import dev.caraalink.hub.ui.LocalHubClock
import dev.caraalink.hub.ui.theme.BackButton
import dev.caraalink.hub.ui.theme.Hub
import dev.caraalink.hub.ui.theme.HubChip
import dev.caraalink.hub.ui.theme.HubGlass
import dev.caraalink.hub.ui.theme.HubIcon
import dev.caraalink.hub.ui.theme.HubIcons
import dev.caraalink.hub.ui.theme.hubClickable
import dev.caraalink.hub.ui.theme.localDigits
import dev.caraalink.hub.ui.voice.VoiceIcons
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

/**
 * Guest mode (FEATURES-v3 F13) around the routed screen: an allowed screen shows as usual; a locked one shows
 * the PIN pad instead. The right PIN turns guest mode off (the owner is back) and the screen opens.
 */
@Composable
fun GuestGate(screen: HubScreen, nav: HubNavigator, content: @Composable () -> Unit) {
    val guest by GuestMode.active.collectAsState()
    val asked by GuestMode.unlockAsked.collectAsState()
    when {
        !guest -> content()
        asked -> GuestPinPad(onBack = GuestMode::dismissUnlock)
        GuestPolicy.allows(screen) -> content()
        else -> GuestPinPad(onBack = { nav.back() })
    }
}

/** The 4-digit pad (mockup 14-guest). Five wrong PINs lock it for 30 s. */
@Composable
fun GuestPinPad(onBack: () -> Unit) {
    val ctx = LocalContext.current
    val clock = LocalHubClock.current
    val pad = remember { GuestUnlock(GuestMode.pinHash(ctx)) { clock.millis() } }
    var entered by remember { mutableStateOf("") }
    var message by remember { mutableStateOf<String?>(null) }
    var wait by remember { mutableIntStateOf(0) }
    val shake = remember { Animatable(0f) }
    val scope = rememberCoroutineScope()
    val c = Hub.colors

    // Counts the 30 s lock down once a second.
    LaunchedEffect(wait) {
        if (wait > 0) { delay(1_000); wait = pad.waitSeconds() }
    }

    fun press(d: Char) {
        if (wait > 0 || entered.length >= GuestPin.LENGTH) return
        entered += d
        if (entered.length < GuestPin.LENGTH) return
        when (val r = pad.tryPin(entered)) {
            GuestUnlock.Result.Unlocked -> GuestMode.set(ctx, false)
            is GuestUnlock.Result.Wrong -> message = ctx.getString(R.string.hub_guest_wrong, r.triesLeft)
            is GuestUnlock.Result.Wait -> { wait = r.seconds; message = null }
        }
        entered = ""
        scope.launch {
            for (x in listOf(18f, -14f, 9f, -5f, 0f)) shake.animateTo(x, spring(stiffness = 3_000f))
        }
    }

    Box(Modifier.fillMaxSize().testTag("guest_pin")) {
        BackButton(onBack, Modifier.align(Alignment.TopStart).padding(start = 22.dp, top = 20.dp))
        HubGlass(Modifier.align(Alignment.Center).width(600.dp)) {
            Column(
                Modifier.padding(horizontal = 40.dp, vertical = 30.dp),
                horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(18.dp),
            ) {
                HubChip(HubIcons.Lock, c.warn, size = 72.dp)
                Text(stringResource(R.string.hub_guest_title), style = Hub.type.title, color = c.textStrong)
                val note = when {
                    wait > 0 -> localDigits(stringResource(R.string.hub_guest_wait, wait))
                    message != null -> localDigits(message!!)
                    else -> stringResource(R.string.hub_guest_sub)
                }
                Text(note, style = Hub.type.body.copy(fontWeight = FontWeight.Normal), color = if (wait > 0 || message != null) c.warn else c.subtle, modifier = Modifier.testTag("guest_note"))
                Row(Modifier.offset { IntOffset(shake.value.roundToInt(), 0) }, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                    repeat(GuestPin.LENGTH) { i ->
                        Box(
                            Modifier.size(56.dp, 66.dp).clip(RoundedCornerShape(16.dp))
                                .background(if (i < entered.length) c.textStrong.copy(alpha = 0.16f) else c.card),
                            contentAlignment = Alignment.Center,
                        ) { if (i < entered.length) Box(Modifier.size(18.dp).clip(CircleShape).background(c.textStrong)) }
                    }
                }
                Keys(enabled = wait == 0, onDigit = ::press, onDelete = { entered = entered.dropLast(1) })
            }
        }
    }
}

@Composable
private fun Keys(enabled: Boolean, onDigit: (Char) -> Unit, onDelete: () -> Unit) {
    // Digits stay in phone order left to right even in Arabic, like a keypad.
    androidx.compose.runtime.CompositionLocalProvider(
        androidx.compose.ui.platform.LocalLayoutDirection provides androidx.compose.ui.unit.LayoutDirection.Ltr,
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(12.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            for (row in listOf("12345", "67890")) {
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    row.forEach { d -> Key(d.toString(), "guest_key_$d", enabled) { onDigit(d) } }
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                val label = stringResource(R.string.hub_guest_delete)
                HubGlass(
                    Modifier.size(132.dp, 56.dp).testTag("guest_delete").semantics { contentDescription = label },
                    onClick = onDelete, radius = 28.dp, contentAlignment = Alignment.Center,
                ) { HubIcon(VoiceIcons.Backspace, tint = Hub.colors.text, size = 26.dp) }
            }
        }
    }
}

@Composable
private fun Key(text: String, tag: String, enabled: Boolean, onClick: () -> Unit) {
    HubGlass(
        Modifier.size(72.dp, 56.dp).testTag(tag), onClick = if (enabled) onClick else null, radius = 28.dp,
        contentAlignment = Alignment.Center,
    ) { Text(text, style = Hub.type.heading, color = if (enabled) Hub.colors.textStrong else Hub.colors.muted) }
}

/** «ضيوف» chip for the Home status bar while guest mode is on; tap for the PIN pad to end it. */
@Composable
fun GuestChip(onClick: () -> Unit = GuestMode::askUnlock) {
    val guest by GuestMode.active.collectAsState()
    if (!guest) return
    Row(
        Modifier.clip(RoundedCornerShape(18.dp)).background(Hub.colors.warn.copy(alpha = 0.18f))
            .hubClickable(onClick = onClick).padding(horizontal = 14.dp, vertical = 4.dp).testTag("guest_chip"),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        HubIcon(HubIcons.Lock, tint = Hub.colors.warn, size = 18.dp)
        Text(stringResource(R.string.hub_guest_chip), style = Hub.type.label.copy(fontWeight = FontWeight.Bold), color = Hub.colors.warn)
    }
}
