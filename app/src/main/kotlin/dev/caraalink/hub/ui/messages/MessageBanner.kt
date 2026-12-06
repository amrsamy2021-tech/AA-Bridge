package dev.caraalink.hub.ui.messages

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import dev.caraalink.R
import dev.caraalink.hub.core.HubBackStack
import dev.caraalink.hub.core.HubScreen
import dev.caraalink.hub.core.HubServices
import dev.caraalink.hub.guest.GuestMode
import dev.caraalink.hub.messages.live.LiveMessageSource
import dev.caraalink.hub.ui.LocalHubTicks
import dev.caraalink.hub.ui.theme.Hub
import dev.caraalink.hub.ui.theme.HubGlass
import dev.caraalink.hub.ui.theme.HubIcon
import dev.caraalink.hub.ui.theme.Pill
import dev.caraalink.hub.ui.voice.VoiceIcons
import dev.caraalink.hub.voice.VoiceAssistant
import kotlinx.coroutines.delay

/**
 * «رسالة من أحمد» over any car screen while driving (FEATURES-v3 F12): the sender only, never the text, so
 * nothing is read off the screen by accident. «اقرا» reads it aloud, «رد» opens driving mode. Gone after 8 s,
 * hidden in guest mode, on the messages and voice screens, and after «اسكت الكل».
 */
@Composable
fun MessageBanner(nav: HubBackStack) {
    val msg by LiveMessageSource.arrived.collectAsState()
    val screen by nav.current.collectAsState()
    val guest by GuestMode.active.collectAsState()
    val ticking = LocalHubTicks.current
    val shown = msg != null && !guest && screen != HubScreen.MESSAGES && screen != HubScreen.VOICE
    LaunchedEffect(msg) {
        if (msg != null && ticking) {
            delay(SHOW_MS)
            LiveMessageSource.dismissBanner()
        }
    }
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        AnimatedVisibility(shown, enter = fadeIn() + slideInVertically { -it }, exit = fadeOut() + slideOutVertically { -it }) {
            val m = msg ?: return@AnimatedVisibility
            HubGlass(Modifier.padding(top = 14.dp).widthIn(min = 520.dp, max = 860.dp).testTag("msg_banner"), hot = Hub.colors.go, radius = 30.dp) {
                Row(
                    Modifier.padding(horizontal = 22.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp),
                ) {
                    HubIcon(VoiceIcons.Chat, tint = Hub.colors.go, size = 30.dp)
                    Column(Modifier.weight(1f, fill = false)) {
                        Text(
                            stringResource(R.string.hub_msg_from, m.sender), style = Hub.type.heading, color = Hub.colors.textStrong,
                            maxLines = 1, overflow = TextOverflow.Ellipsis,
                        )
                    }
                    Pill(Modifier.testTag("msg_banner_read"), accent = Hub.colors.warn, onClick = {
                        (HubServices.voice as? VoiceAssistant)?.speak("${m.sender} بيقول: ${m.text}")
                        LiveMessageSource.dismissBanner()
                    }) {
                        HubIcon(VoiceIcons.Speaker, tint = Hub.colors.warn, size = 22.dp)
                        Text(stringResource(R.string.hub_msg_read), style = Hub.type.label.copy(fontWeight = FontWeight.Bold), color = Hub.colors.textStrong)
                    }
                    Pill(Modifier.testTag("msg_banner_open"), accent = Hub.colors.go, onClick = {
                        LiveMessageSource.dismissBanner()
                        nav.go(HubScreen.MESSAGES)
                    }) {
                        Text(stringResource(R.string.hub_msg_reply), style = Hub.type.label.copy(fontWeight = FontWeight.Bold), color = Hub.colors.textStrong)
                    }
                }
            }
        }
    }
}

private const val SHOW_MS = 8_000L
