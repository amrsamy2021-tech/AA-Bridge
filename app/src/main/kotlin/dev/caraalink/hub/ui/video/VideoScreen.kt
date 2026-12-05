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
import dev.caraalink.R
import dev.caraalink.hub.core.HubNavigator
import dev.caraalink.hub.core.HubServices
import dev.caraalink.hub.ui.theme.Hub
import dev.caraalink.hub.ui.theme.HubDimens
import dev.caraalink.hub.ui.theme.HubChip
import dev.caraalink.hub.ui.theme.HubGlass
import dev.caraalink.hub.ui.theme.HubIcon
import dev.caraalink.hub.ui.theme.HubIcons
import dev.caraalink.hub.ui.theme.HubThemes
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.width
import dev.caraalink.hub.ui.theme.BackButton
import androidx.compose.foundation.layout.Spacer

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
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            ParkedPill(moving = drive.moving)
            Spacer(Modifier.weight(1f))
            BackButton({ nav.back() })
        }
        Box(
            Modifier.fillMaxSize().padding(top = 16.dp).clip(RoundedCornerShape(HubDimens.CardRadius)).background(Color(0xFF05070A)),
        ) {
            if (unlocked) {
                host.Player(Modifier.fillMaxSize().testTag("video_player")) { player = it }
            }
            if (drive.moving) MovingCover(locked = !unlocked)
        }
    }
}

/** "شغال لإن العربية واقفة" in green, or the lock reason in amber while moving. Sits on the reading side. */
@Composable
private fun ParkedPill(moving: Boolean) {
    val color = if (moving) Hub.colors.warn else Hub.colors.accent1
    run {
        HubGlass(radius = 30.dp) {
            Row(Modifier.padding(horizontal = 22.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                HubIcon(HubIcons.Lock, tint = color, size = 20.dp)
                Text(stringResource(if (moving) R.string.hub_video_locked_title else R.string.hub_video_parked_pill),
                    style = Hub.type.body, color = color)
            }
        }
    }
}

@Composable
private fun MovingCover(locked: Boolean) {
    val c = Hub.colors
    Box(
        Modifier.fillMaxSize().background(Color(0xFF05070A).copy(alpha = if (locked) 1f else 0.9f))
            // Swallow every touch so nothing under the cover can start the video.
            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) {}
            .testTag(if (locked) "video_locked" else "video_paused_moving"),
        contentAlignment = Alignment.Center,
    ) {
        HubGlass(Modifier.width(620.dp)) {
            Column(Modifier.fillMaxWidth().padding(36.dp), horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(14.dp)) {
                HubChip(HubIcons.Lock, HubThemes.TileVideo, size = 76.dp)
                Text(
                    stringResource(if (locked) R.string.hub_video_locked_title else R.string.hub_video_paused_moving),
                    style = Hub.type.headline, color = c.textStrong, textAlign = TextAlign.Center,
                )
                Text(stringResource(R.string.hub_video_locked_text), style = Hub.type.body, color = c.label, textAlign = TextAlign.Center)
            }
        }
    }
}
