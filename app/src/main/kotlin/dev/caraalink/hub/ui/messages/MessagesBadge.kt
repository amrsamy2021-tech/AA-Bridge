package dev.caraalink.hub.ui.messages

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import dev.caraalink.hub.core.HubServices
import dev.caraalink.hub.guest.GuestMode
import dev.caraalink.hub.ui.theme.Hub
import dev.caraalink.hub.ui.theme.HubIcon
import dev.caraalink.hub.ui.theme.hubClickable
import dev.caraalink.hub.ui.theme.localDigits
import dev.caraalink.hub.ui.voice.VoiceIcons

/** Status-bar capsule with the number of messages received while driving; nothing when there are none or for guests. */
@Composable
fun MessagesBadge(onClick: () -> Unit) {
    val inbox by HubServices.messages.inbox.collectAsState()
    val guest by GuestMode.active.collectAsState()
    if (inbox.isEmpty() || guest) return
    Row(
        Modifier.height(32.dp).clip(RoundedCornerShape(16.dp)).background(Hub.colors.go.copy(alpha = 0.18f))
            .hubClickable(onClick = onClick).padding(horizontal = 12.dp).testTag("msg_badge"),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        HubIcon(VoiceIcons.Chat, tint = Hub.colors.go, size = 18.dp)
        Text(localDigits(inbox.size.toString()), style = Hub.type.caption.copy(fontWeight = FontWeight.ExtraBold), color = Hub.colors.textStrong)
    }
    Spacer(Modifier.width(14.dp))
}
