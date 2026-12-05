package dev.caraalink.hub.ui.aa

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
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
import dev.caraalink.hub.core.PrayerName
import dev.caraalink.hub.ui.theme.Hub
import dev.caraalink.hub.ui.theme.HubCard
import dev.caraalink.hub.ui.theme.HubDimens
import dev.caraalink.hub.ui.theme.hubClickable
import dev.caraalink.hub.ui.theme.localDigits

// Cards for what plays and where to turn. Used by the split sidebar here, and by Home (WS2) when present:
// HomeScreen calls NavStepCard(step) and NowPlayingCard(np, HubServices.media::send) with null-checks.

/** Google Maps' next turn: arrow, distance, instruction, arrival time. */
@Composable
fun NavStepCard(step: NavStep, modifier: Modifier = Modifier, compact: Boolean = false) {
    val c = Hub.colors
    HubCard(modifier.testTag("nav_step_card"), background = c.aaTile, borderColor = Color.White.copy(alpha = 0.15f)) {
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = if (compact) 10.dp else 16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            val iconSize = if (compact) 44.dp else 64.dp
            val icon = step.icon
            if (icon != null) {
                Image(icon.asImageBitmap(), null, Modifier.size(iconSize))
            } else {
                Text(turnArrow(step.instruction), fontSize = (iconSize.value * 0.8f).sp, color = Color.White,
                    modifier = Modifier.size(iconSize))
            }
            Column(Modifier.weight(1f)) {
                step.distance?.let {
                    Text(localDigits(it), style = (if (compact) Hub.type.heading else Hub.type.title), color = Color.White,
                        maxLines = 1)
                }
                Text(
                    step.street ?: step.instruction, style = if (compact) Hub.type.caption else Hub.type.body,
                    color = Color.White.copy(alpha = 0.92f), maxLines = if (compact) 1 else 2, overflow = TextOverflow.Ellipsis,
                )
            }
            if (!compact) step.eta?.let {
                Text(stringResource(R.string.hub_aa_eta, localDigits(it)), style = Hub.type.label, color = Color.White)
            }
        }
    }
}

/** Title, artist, art, progress and controls of what plays on the phone. [compact]: play/pause only. */
@Composable
fun NowPlayingCard(np: NowPlaying, onCmd: (MediaCmd) -> Unit, modifier: Modifier = Modifier, compact: Boolean = false) {
    val c = Hub.colors
    HubCard(modifier.testTag("now_playing_card")) {
        Column(Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                AlbumArt(np, if (compact) 64.dp else 76.dp)
                Column(Modifier.weight(1f)) {
                    Text(np.title, style = Hub.type.body.copy(fontWeight = FontWeight.Bold), color = c.textStrong,
                        maxLines = 1, overflow = TextOverflow.Ellipsis)
                    np.artist?.let {
                        Text(it, style = Hub.type.caption, color = c.muted, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
                if (!compact) MediaButton("⏮", R.string.hub_aa_previous, "media_previous") { onCmd(MediaCmd.PREVIOUS) }
                MediaButton(if (np.playing) "⏸" else "▶", R.string.hub_aa_play_pause, "media_play_pause") {
                    onCmd(MediaCmd.PLAY_PAUSE)
                }
                if (!compact) MediaButton("⏭", R.string.hub_aa_next, "media_next") { onCmd(MediaCmd.NEXT) }
            }
            val pos = np.positionMs
            val dur = np.durationMs
            if (pos != null && dur != null && dur > 0) {
                val f = (pos.toFloat() / dur).coerceIn(0f, 1f)
                Box(Modifier.fillMaxWidth().height(4.dp).clip(RoundedCornerShape(2.dp)).background(c.track)) {
                    Box(Modifier.fillMaxWidth(f).height(4.dp).clip(RoundedCornerShape(2.dp)).background(c.accent1))
                }
            }
        }
    }
}

@Composable
private fun AlbumArt(np: NowPlaying, size: Dp) {
    val shape = RoundedCornerShape(14.dp)
    val art = np.art
    if (art != null) {
        Image(art.asImageBitmap(), null, Modifier.size(size).clip(shape), contentScale = ContentScale.Crop)
    } else {
        Box(
            Modifier.size(size).clip(shape).background(Brush.linearGradient(listOf(Color(0xFFFF4D8D), Color(0xFF8B5CF6)))),
            contentAlignment = Alignment.Center,
        ) { Text("♪", fontSize = (size.value * 0.45f).sp, color = Color.White) }
    }
}

@Composable
private fun MediaButton(symbol: String, label: Int, tag: String, onClick: () -> Unit) {
    val description = stringResource(label)
    Box(
        Modifier.size(HubDimens.MinTouch).clip(RoundedCornerShape(18.dp)).background(Color.White.copy(alpha = 0.08f))
            .hubClickable(onClick = onClick).testTag(tag).semantics { contentDescription = description },
        contentAlignment = Alignment.Center,
    ) { Text(symbol, fontSize = 26.sp, color = Hub.colors.textStrong) }
}

/** A text arrow for a turn when Maps sent no icon. */
internal fun turnArrow(instruction: String): String {
    val i = instruction.lowercase()
    return when {
        "u-turn" in i || "دوران" in i || "ارجع" in i -> "↶"
        "left" in i || "يسار" in i -> "↰"
        "right" in i || "يمين" in i -> "↱"
        else -> "↑"
    }
}

@Composable
internal fun prayerLabel(name: PrayerName): String = stringResource(
    when (name) {
        PrayerName.FAJR -> R.string.hub_prayer_fajr
        PrayerName.SUNRISE -> R.string.hub_prayer_sunrise
        PrayerName.DHUHR -> R.string.hub_prayer_dhuhr
        PrayerName.ASR -> R.string.hub_prayer_asr
        PrayerName.MAGHRIB -> R.string.hub_prayer_maghrib
        PrayerName.ISHA -> R.string.hub_prayer_isha
    },
)
