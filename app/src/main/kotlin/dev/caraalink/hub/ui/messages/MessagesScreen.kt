package dev.caraalink.hub.ui.messages

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringArrayResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.caraalink.R
import dev.caraalink.hub.core.HubNavigator
import dev.caraalink.hub.core.HubScreen
import dev.caraalink.hub.core.HubServices
import dev.caraalink.hub.core.Msg
import dev.caraalink.hub.messages.MessageApp
import dev.caraalink.hub.messages.MessageParser
import dev.caraalink.hub.messages.live.LiveMessageSource
import dev.caraalink.hub.ui.LocalHubSettings
import dev.caraalink.hub.ui.rememberHubNow
import dev.caraalink.hub.ui.theme.BackButton
import dev.caraalink.hub.ui.theme.Hub
import dev.caraalink.hub.ui.theme.HubGlass
import dev.caraalink.hub.ui.theme.HubIcon
import dev.caraalink.hub.ui.theme.HubIcons
import dev.caraalink.hub.ui.theme.HubPrimaryButton
import dev.caraalink.hub.ui.theme.Pill
import dev.caraalink.hub.ui.theme.hubClickable
import dev.caraalink.hub.ui.theme.localDigits
import dev.caraalink.hub.ui.voice.VoiceIcons
import dev.caraalink.hub.voice.VoiceAssistant
import kotlinx.coroutines.launch
import java.time.Instant
import java.util.Locale

/**
 * Driving mode (FEATURES-v3 F12, mockup 13-autoreply): the selected message big with «بقراها» and whether an
 * auto-reply went out, quick replies by tap, everything missed while driving, and «رد بالصوت» /
 * «اسكت الكل لحد ما أوصل». Keep the signature: HubRoot calls it.
 */
@Composable
fun MessagesScreen(nav: HubNavigator) {
    val inbox by HubServices.messages.inbox.collectAsState()
    var selectedKey by remember { mutableStateOf<String?>(null) }
    val selected = inbox.firstOrNull { it.key == selectedKey } ?: inbox.firstOrNull()
    var note by remember { mutableStateOf<String?>(null) }
    val silenced by LiveMessageSource.silenced.collectAsState()
    val scope = rememberCoroutineScope()
    val ctx = LocalContext.current
    val c = Hub.colors

    fun send(m: Msg, text: String) = scope.launch {
        note = if (HubServices.messages.reply(m.key, text)) ctx.getString(R.string.hub_msg_sent, m.sender)
        else ctx.getString(R.string.hub_msg_send_failed)
    }

    Column(
        Modifier.fillMaxSize().padding(horizontal = 24.dp, vertical = 18.dp).testTag("hub_messages"),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            BackButton({ nav.back() })
            Spacer(Modifier.width(18.dp))
            Text(stringResource(R.string.hub_msg_title), style = Hub.type.title, color = c.textStrong)
            Spacer(Modifier.weight(1f))
            note?.let { Text(it, style = Hub.type.body, color = c.go, modifier = Modifier.padding(end = 16.dp).testTag("msg_note")) }
            val auto = LocalHubSettings.current.autoReplyOn
            Pill(accent = if (auto) c.go else c.muted) {
                Text(
                    stringResource(if (auto) R.string.hub_msg_autoreply_on else R.string.hub_msg_autoreply_off),
                    style = Hub.type.label.copy(fontWeight = FontWeight.Bold), color = c.textStrong,
                )
            }
        }
        if (selected == null) {
            Empty(Modifier.weight(1f))
        } else {
            Row(Modifier.fillMaxWidth().height(250.dp), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                Current(selected, Modifier.weight(1.05f).fillMaxHeight())
                QuickReplies(selected, Modifier.weight(1f).fillMaxHeight(), onSend = { send(selected, it) }, onLocation = {
                    val d = HubServices.drive.state.value
                    if (d.lat != null && d.lon != null) {
                        send(selected, "https://maps.google.com/?q=%.6f,%.6f".format(Locale.US, d.lat, d.lon))
                    }
                })
            }
            Missed(inbox, selected.key, Modifier.weight(1f)) { selectedKey = it }
        }
        Row(Modifier.fillMaxWidth().height(68.dp), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            HubPrimaryButton({ nav.go(HubScreen.VOICE) }, c.go, Modifier.weight(1f).fillMaxHeight().testTag("msg_reply_voice"), sheen = false) {
                HubIcon(VoiceIcons.Mic, tint = Color.White, size = 26.dp)
                Text(stringResource(R.string.hub_msg_reply_voice), style = Hub.type.body.copy(fontWeight = FontWeight.ExtraBold), color = Color.White)
            }
            HubGlass(
                Modifier.weight(1f).fillMaxHeight().testTag("msg_silence"),
                onClick = { LiveMessageSource.silenceUntilParked() }, radius = 22.dp, contentAlignment = Alignment.Center,
            ) {
                Text(
                    stringResource(if (silenced) R.string.hub_msg_silenced else R.string.hub_msg_silence),
                    style = Hub.type.body.copy(fontWeight = FontWeight.ExtraBold), color = if (silenced) c.muted else c.textStrong,
                )
            }
        }
    }
}

/** The message on top: avatar, sender · app, how long ago, the text, read aloud, auto-reply sent. */
@Composable
private fun Current(m: Msg, modifier: Modifier) {
    val c = Hub.colors
    HubGlass(modifier.testTag("msg_current"), hot = c.go) {
        Column(Modifier.fillMaxSize().padding(22.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Avatar(m.sender)
                Spacer(Modifier.width(14.dp))
                Column(Modifier.weight(1f)) {
                    Text("${m.sender} · ${appName(m.app)}", style = Hub.type.heading, color = c.textStrong, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(ago(m.atMs), style = Hub.type.caption, color = c.label)
                }
                ReadButton(m)
            }
            Text(
                "«${localDigits(m.text)}»", style = Hub.type.title.copy(fontSize = 32.sp), color = c.textStrong,
                maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f),
            )
            if (m.autoReplied) {
                Pill(accent = c.go) {
                    HubIcon(VoiceIcons.Check, tint = c.go, size = 20.dp)
                    Text(stringResource(R.string.hub_msg_auto_sent), style = Hub.type.label.copy(fontWeight = FontWeight.Bold), color = c.textStrong)
                }
            }
        }
    }
}

@Composable
private fun ReadButton(m: Msg) {
    val voice = HubServices.voice as? VoiceAssistant
    Pill(Modifier.testTag("msg_read"), accent = Hub.colors.warn, onClick = { voice?.speak("${m.sender} بيقول: ${m.text}") }) {
        HubIcon(VoiceIcons.Speaker, tint = Hub.colors.warn, size = 22.dp)
        Text(stringResource(R.string.hub_msg_read), style = Hub.type.label.copy(fontWeight = FontWeight.Bold), color = Hub.colors.textStrong)
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun QuickReplies(m: Msg, modifier: Modifier, onSend: (String) -> Unit, onLocation: () -> Unit) {
    HubGlass(modifier.testTag("msg_quick")) {
        Column(Modifier.fillMaxSize().padding(22.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            Text(stringResource(R.string.hub_msg_quick), style = Hub.type.label, color = Hub.colors.label)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                val enabled = m.canReply
                stringArrayResource(R.array.hub_msg_quick_replies).forEach { text -> ReplyChip(localDigits(text), enabled) { onSend(text) } }
                ReplyChip(stringResource(R.string.hub_msg_location), enabled, onLocation)
            }
        }
    }
}

@Composable
private fun ReplyChip(text: String, enabled: Boolean, onClick: () -> Unit) {
    HubGlass(
        Modifier.heightIn(min = 56.dp).testTag("msg_quick_reply"), onClick = if (enabled) onClick else null, radius = 28.dp,
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text, style = Hub.type.body.copy(fontWeight = FontWeight.Bold),
            color = if (enabled) Hub.colors.textStrong else Hub.colors.muted, modifier = Modifier.padding(horizontal = 20.dp),
        )
    }
}

/** Everything that came in while driving, newest first; tap one to put it on top. */
@Composable
private fun Missed(inbox: List<Msg>, selected: String, modifier: Modifier, onPick: (String) -> Unit) {
    val c = Hub.colors
    HubGlass(modifier.fillMaxWidth().testTag("msg_missed")) {
        Column(Modifier.fillMaxSize().padding(horizontal = 22.dp, vertical = 16.dp)) {
            Text(stringResource(R.string.hub_msg_missed), style = Hub.type.label, color = c.label)
            Column(Modifier.verticalScroll(rememberScrollState())) {
                inbox.forEach { m ->
                    Row(
                        Modifier.fillMaxWidth().heightIn(min = 64.dp).hubClickable { onPick(m.key) }
                            .background(if (m.key == selected) c.accent2.copy(alpha = 0.08f) else Color.Transparent)
                            .padding(horizontal = 6.dp).testTag("msg_row"),
                        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp),
                    ) {
                        HubIcon(iconOf(m), tint = if (m.app == MessageApp.CALL.key) c.hot else c.accent2, size = 26.dp)
                        Text(m.sender, style = Hub.type.body.copy(fontWeight = FontWeight.ExtraBold), color = c.textStrong, maxLines = 1, modifier = Modifier.width(220.dp))
                        Text(localDigits(m.text), style = Hub.type.body.copy(fontWeight = FontWeight.Normal), color = c.subtle, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                        Text(clockOf(m.atMs), style = Hub.type.caption, color = c.label)
                    }
                }
            }
        }
    }
}

@Composable
private fun Empty(modifier: Modifier) {
    HubGlass(modifier.fillMaxWidth().testTag("msg_empty"), contentAlignment = Alignment.Center) {
        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) {
            HubIcon(VoiceIcons.Chat, tint = Hub.colors.muted, size = 56.dp)
            Text(stringResource(R.string.hub_msg_empty), style = Hub.type.title, color = Hub.colors.textStrong)
            Text(stringResource(R.string.hub_msg_empty_hint), style = Hub.type.body.copy(fontWeight = FontWeight.Normal), color = Hub.colors.muted)
        }
    }
}

@Composable
private fun Avatar(name: String) {
    Box(
        Modifier.size(64.dp).clip(CircleShape).background(Hub.colors.accent2.copy(alpha = 0.25f)),
        contentAlignment = Alignment.Center,
    ) { Text(name.trim().take(1), style = Hub.type.heading, color = Hub.colors.textStrong) }
}

private fun iconOf(m: Msg): ImageVector = when {
    m.text == MessageParser.MISSED_CALL_TEXT -> VoiceIcons.CallMissed
    m.group -> HubIcons.Bell
    else -> VoiceIcons.Chat
}

private fun appName(app: String): String = when (app) {
    MessageApp.WHATSAPP.key -> "واتساب"
    MessageApp.SMS.key -> "رسالة"
    MessageApp.TELEGRAM.key -> "تيليجرام"
    else -> "مكالمة"
}

@Composable
private fun ago(atMs: Long): String {
    val now = rememberHubNow().toInstant().toEpochMilli()
    val min = ((now - atMs) / 60_000).toInt()
    return if (min < 1) stringResource(R.string.hub_msg_now) else localDigits(stringResource(R.string.hub_msg_min_ago, min))
}

@Composable
private fun clockOf(atMs: Long): String {
    val zone = rememberHubNow().zone
    val t = Instant.ofEpochMilli(atMs).atZone(zone)
    val h = (t.hour % 12).let { if (it == 0) 12 else it }
    return localDigits("%d:%02d".format(Locale.US, h, t.minute))
}
