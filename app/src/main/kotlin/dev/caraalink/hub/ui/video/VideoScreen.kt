package dev.caraalink.hub.ui.video

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.caraalink.R
import dev.caraalink.hub.core.HubNavigator
import dev.caraalink.hub.core.HubServices
import dev.caraalink.hub.ui.theme.Hub
import dev.caraalink.hub.ui.theme.HubDimens
import dev.caraalink.hub.ui.trips.ScreenHeader

/**
 * Video, only while parked (C-2, C-3). Opened while moving: a lock screen, and the player is never created.
 * Car starts moving while it plays: paused at once and covered by a banner that blocks touches.
 * Car stops again: the banner goes, the video stays paused until someone taps play.
 */
@Composable
fun VideoScreen(nav: HubNavigator) {
    val drive by HubServices.drive.state.collectAsState()
    val host = LocalVideoPlayerHost.current
    // The player exists only once the car has been parked while this screen is open.
    var unlocked by remember { mutableStateOf(!drive.moving) }
    if (!drive.moving) unlocked = true
    var player by remember { mutableStateOf<HubVideoPlayer?>(null) }

    LaunchedEffect(drive.moving, player) {
        val p = player ?: return@LaunchedEffect
        if (drive.moving) p.pause() else p.unfreeze()
    }

    Column(Modifier.fillMaxSize().padding(HubDimens.ScreenPadding).testTag("hub_video")) {
        ScreenHeader(stringResource(R.string.hub_title_video), onBack = { nav.back() })
        Box(Modifier.fillMaxSize().padding(top = 14.dp).clip(RoundedCornerShape(HubDimens.CardRadius)).background(Color.Black)) {
            if (unlocked) {
                host.Player(Modifier.fillMaxSize().testTag("video_player")) { player = it }
            }
            if (drive.moving) MovingCover(locked = !unlocked)
        }
    }
}

@Composable
private fun MovingCover(locked: Boolean) {
    val c = Hub.colors
    Box(
        Modifier.fillMaxSize().background(c.background.copy(alpha = if (locked) 1f else 0.92f))
            // Swallow every touch so nothing under the cover can start the video.
            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) {}
            .testTag(if (locked) "video_locked" else "video_paused_moving"),
        contentAlignment = Alignment.Center,
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text("🔒", fontSize = 72.sp)
            Text(
                stringResource(if (locked) R.string.hub_video_locked_title else R.string.hub_video_paused_moving),
                style = Hub.type.headline, color = c.textStrong, textAlign = TextAlign.Center,
            )
            Text(stringResource(R.string.hub_video_locked_text), style = Hub.type.heading, color = c.warn)
        }
    }
}
