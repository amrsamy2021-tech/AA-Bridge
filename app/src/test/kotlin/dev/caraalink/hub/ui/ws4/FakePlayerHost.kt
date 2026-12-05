package dev.caraalink.hub.ui.ws4

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.sp
import dev.caraalink.hub.ui.video.HubVideoPlayer
import dev.caraalink.hub.ui.video.VideoPlayerHost

/** Stands in for the WebView: counts creations, pauses and un-freezes; never plays anything by itself. */
class FakePlayerHost : VideoPlayerHost {
    var created = 0
    var pauses = 0
    var unfreezes = 0
    var plays = 0

    val player = object : HubVideoPlayer {
        override fun pause() { pauses++ }
        override fun unfreeze() { unfreezes++ }
    }

    @Composable
    override fun Player(modifier: Modifier, onReady: (HubVideoPlayer) -> Unit) {
        LaunchedEffect(Unit) { created++; onReady(player) }
        Box(modifier.background(Color(0xFF181818)), contentAlignment = Alignment.Center) {
            Text("▶  YouTube", color = Color.White, fontSize = 40.sp)
        }
    }
}
