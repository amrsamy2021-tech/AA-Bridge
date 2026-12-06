package dev.caraalink.hub.ui.aa

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.caraalink.R
import dev.caraalink.hub.core.MediaCmd
import dev.caraalink.hub.core.NavStep
import dev.caraalink.hub.core.NowPlaying
import dev.caraalink.hub.ui.theme.tightLine
import dev.caraalink.hub.ui.theme.Hub
import dev.caraalink.hub.ui.theme.HubDimens
import dev.caraalink.hub.ui.theme.HubGlass
import dev.caraalink.hub.ui.theme.HubIcon
import dev.caraalink.hub.ui.theme.HubIcons
import dev.caraalink.hub.ui.theme.hubClickable
import dev.caraalink.hub.ui.theme.localDigits
import dev.caraalink.hub.ui.theme.numerals
import dev.caraalink.hub.ui.theme.softShadow

// Cards for what plays and where to turn (PLAN §9 "Night cockpit"). Used by the split sidebar, and by Home
// (WS2) when present: NavStepCard(step, compact = true) and NowPlayingCard(np, HubServices.media::send, compact = true).

private val NavGreenTop = Color(0xFF1F9A66)
private val NavGreenBottom = Color(0xFF0D5A3B)

/** Google Maps' next turn: lit green panel with a soft green glow, turn icon, distance, street, arrival time. */
@Composable
fun NavStepCard(step: NavStep, modifier: Modifier = Modifier, compact: Boolean = false) {
    val r = HubDimens.CardRadius
    Box(
        modifier.testTag("nav_step_card")
            .drawBehind {
                val cr = r.toPx()
                softShadow(NavGreenTop.copy(alpha = 0.45f), cr, blur = 22.dp.toPx(), offsetY = 8.dp.toPx(), spread = -4.dp.toPx())
                drawRoundRect(Brush.linearGradient(listOf(NavGreenTop, NavGreenBottom)), cornerRadius = CornerRadius(cr))
                drawRoundRect(Brush.verticalGradient(0f to Color.White.copy(alpha = 0.16f), 0.5f to Color.Transparent),
                    cornerRadius = CornerRadius(cr))
            }
            .border(1.dp, Brush.verticalGradient(listOf(Color.White.copy(alpha = 0.30f), Color.White.copy(alpha = 0.05f))),
                RoundedCornerShape(r)),
    ) {
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = if (compact) 12.dp else 18.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            val iconSize = if (compact) 44.dp else 60.dp
            val icon = step.icon
            if (icon != null) Image(icon.asImageBitmap(), null, Modifier.size(iconSize))
            else TurnIcon(step.instruction, Color.White, iconSize)
            Column(Modifier.weight(1f)) {
                step.distance?.let {
                    Text(localDigits(it), maxLines = 1, color = Color.White,
                        modifier = Modifier.tightLine(if (compact) 33.dp else 44.dp),
                        style = Hub.type.number.copy(fontSize = if (compact) 30.sp else 40.sp, lineHeight = if (compact) 34.sp else 44.sp))
                }
                Text(
                    localDigits(step.street ?: step.instruction), color = Color.White.copy(alpha = 0.88f),
                    style = (if (compact) Hub.type.caption else Hub.type.body).copy(fontWeight = FontWeight.SemiBold),
                    maxLines = if (compact) 1 else 2, overflow = TextOverflow.Ellipsis,
                )
            }
            if (!compact) step.eta?.let {
                Text(
                    stringResource(R.string.hub_aa_eta, localDigits(it)), style = Hub.type.label, color = Color.White,
                    modifier = Modifier.clip(RoundedCornerShape(20.dp)).background(Color.Black.copy(alpha = 0.22f))
                        .padding(horizontal = 12.dp, vertical = 4.dp),
                )
            }
        }
    }
}

/** What plays on the phone: art, title, artist, progress, controls. [compact]: play/pause only, no times. */
@Composable
fun NowPlayingCard(np: NowPlaying, onCmd: (MediaCmd) -> Unit, modifier: Modifier = Modifier, compact: Boolean = false) {
    val c = Hub.colors
    HubGlass(modifier.testTag("now_playing_card")) {
        Row(
            Modifier.fillMaxWidth().padding(14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            AlbumArt(np, if (compact) 64.dp else 84.dp)
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Text(np.title, style = Hub.type.body.copy(fontWeight = FontWeight.Bold, fontSize = 19.sp), color = c.textStrong,
                    maxLines = 1, overflow = TextOverflow.Ellipsis)
                np.artist?.let {
                    Text(it, style = Hub.type.label.copy(fontSize = 14.sp), color = c.label, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                Progress(np, showTimes = !compact)
            }
            if (!compact) MediaButton(HubIcons.Next, R.string.hub_aa_previous, "media_previous", mirrored = true) { onCmd(MediaCmd.PREVIOUS) }
            MediaButton(if (np.playing) HubIcons.Pause else HubIcons.Play, R.string.hub_aa_play_pause, "media_play_pause") {
                onCmd(MediaCmd.PLAY_PAUSE)
            }
            if (!compact) MediaButton(HubIcons.Next, R.string.hub_aa_next, "media_next") { onCmd(MediaCmd.NEXT) }
        }
    }
}

@Composable
private fun Progress(np: NowPlaying, showTimes: Boolean) {
    val c = Hub.colors
    val pos = np.positionMs
    val dur = np.durationMs
    if (pos == null || dur == null || dur <= 0) return
    val f = (pos.toFloat() / dur).coerceIn(0f, 1f)
    Column(Modifier.padding(top = 6.dp)) {
        Box(Modifier.fillMaxWidth().height(4.dp).clip(RoundedCornerShape(2.dp)).background(Color.White.copy(alpha = 0.10f))) {
            Box(Modifier.fillMaxWidth(f).height(4.dp).clip(RoundedCornerShape(2.dp))
                .background(Brush.horizontalGradient(listOf(c.accent1, c.accent2))))
        }
        if (showTimes) Row(Modifier.fillMaxWidth().padding(top = 4.dp), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(clock(pos), style = Hub.type.caption.copy(fontSize = 12.sp).numerals(), color = c.label)
            Text(clock(dur), style = Hub.type.caption.copy(fontSize = 12.sp).numerals(), color = c.label)
        }
    }
}

@Composable
private fun clock(ms: Long): String {
    val s = ms / 1000
    return localDigits(String.format(java.util.Locale.US, "%d:%02d", s / 60, s % 60))
}

@Composable
private fun AlbumArt(np: NowPlaying, size: Dp) {
    val shape = RoundedCornerShape(16.dp)
    val art = np.art
    val m = Modifier.size(size).drawBehind {
        softShadow(Color.Black.copy(alpha = 0.45f), 16.dp.toPx(), blur = 14.dp.toPx(), offsetY = 6.dp.toPx(), spread = -4.dp.toPx())
    }.clip(shape)
    if (art != null) {
        Image(art.asImageBitmap(), null, m, contentScale = ContentScale.Crop)
    } else {
        Box(
            // No cover: the clay music note on a warm brown tile (PLAN §8 row 16); line icon if the art is missing.
            m.background(Brush.linearGradient(listOf(Color(0xFF8A5A36), Color(0xFF4E3220)))),
            contentAlignment = Alignment.Center,
        ) { HubIcon(HubIcons.Music, tint = Color.White.copy(alpha = 0.9f), size = size * 0.72f) }
    }
}

@Composable
private fun MediaButton(icon: androidx.compose.ui.graphics.vector.ImageVector, label: Int, tag: String, mirrored: Boolean = false, onClick: () -> Unit) {
    val description = stringResource(label)
    Box(
        Modifier.size(HubDimens.MinTouch).clip(CircleShape)
            .background(Brush.verticalGradient(listOf(Color.White.copy(alpha = 0.12f), Color.White.copy(alpha = 0.04f))))
            .border(1.dp, Color.White.copy(alpha = 0.12f), CircleShape)
            .hubClickable(onClick = onClick).testTag(tag).semantics { contentDescription = description },
        contentAlignment = Alignment.Center,
    ) {
        HubIcon(icon, Modifier.graphicsLayer { if (mirrored) scaleX = -1f }, tint = Hub.colors.textStrong, size = 26.dp)
    }
}
