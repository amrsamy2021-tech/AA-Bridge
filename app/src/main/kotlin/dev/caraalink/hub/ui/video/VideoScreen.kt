package dev.caraalink.hub.ui.video

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import dev.caraalink.hub.core.HubNavigator
import dev.caraalink.hub.ui.theme.BackButton
import dev.caraalink.hub.ui.theme.HubDimens

/**
 * Video, any time (Amr, 2026-12-05: no parked-only lock). The player is created as soon as the screen opens
 * and keeps playing while the car moves; nothing pauses it.
 */
@Composable
fun VideoScreen(nav: HubNavigator) {
    val host = LocalVideoPlayerHost.current
    Column(Modifier.fillMaxSize().padding(HubDimens.ScreenPadding).testTag("hub_video")) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Spacer(Modifier.weight(1f))
            BackButton({ nav.back() })
        }
        Box(
            Modifier.fillMaxSize().padding(top = 16.dp).clip(RoundedCornerShape(HubDimens.CardRadius)).background(Color(0xFF05070A)),
        ) {
            host.Player(Modifier.fillMaxSize().testTag("video_player")) { }
        }
    }
}
