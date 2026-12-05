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
import androidx.compose.ui.draw.shadow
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
import dev.caraalink.hub.ui.theme.HubDimens
import dev.caraalink.hub.ui.theme.hubClickable
import dev.caraalink.hub.ui.theme.localDigits

// Cards for what plays and where to turn. Used by the split sidebar here, and by Home (WS2) when present:
// HomeScreen calls NavStepCard(step) and NowPlayingCard(np, HubServices.media::send) with null-checks.

/** Google Maps' next turn: lit green panel, turn icon, distance, street, arrival time. */
@Composable
fun NavStepCard(step: NavStep, modifier: Modifier = Modifier, compact: Boolean = false) {
    val c = Hub.colors
    val shape = RoundedCornerShape(24.dp)
    val green = Color(0xFF1E9E63)
    Box(
        modifier.testTag("nav_step_card")
            .shadow(16.dp, shape, ambientColor = green, spotColor = green)
            .clip(shape)
            .background(Brush.linearGradient(listOf(Color(0xFF23B472), Color(0xFF0E6B45))))
            .background(Brush.verticalGradient(listOf(Color.White.copy(alpha = 0.16f), Color.Transparent)))
            .border(1.dp, Color.White.copy(alpha = 0.22f), shape),
    ) {
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = if (compact) 10.dp else 16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            val iconSize = if (compact) 52.dp else 72.dp
            Box(
                Modifier.size(iconSize).clip(RoundedCornerShape(16.dp)).background(Color.Black.copy(alpha = 0.18f)),
                contentAlignment = Alignment.Center,
            ) {
                val icon = step.icon
                if (icon != null) Image(icon.asImageBitmap(), null, Modifier.size(iconSize * 0.75f))
                else AaGlyph(turnIcon(step.instruction), Color.White, iconSize * 0.7f)
            }
            Column(Modifier.weight(1f)) {
                step.distance?.let {
                    Text(localDigits(it), color = Color.White, maxLines = 1,
                        style = Hub.type.title.copy(fontSize = if (compact) 26.sp else 34.sp, lineHeight = if (compact) 30.sp else 38.sp))
                }
                Text(
                    step.street ?: step.instruction, color = Color.White.copy(alpha = 0.9f),
                    style = (if (compact) Hub.type.caption else Hub.type.body).copy(fontWeight = FontWeight.SemiBold),
                    maxLines = if (compact) 1 else 2, overflow = TextOverflow.Ellipsis,
                )
            }
            if (!compact) step.eta?.let {
                Text(
                    stringResource(R.string.hub_aa_eta, localDigits(it)), style = Hub.type.label, color = Color.White,
                    modifier = Modifier.clip(RoundedCornerShape(20.dp)).background(Color.Black.copy(alpha = 0.2f))
                        .padding(horizontal = 12.dp, vertical = 4.dp),
                )
            }
        }
    }
}

/** What plays on the phone: art, title, artist, progress with times, controls. [compact]: play/pause only. */
@Composable
fun NowPlayingCard(np: NowPlaying, onCmd: (MediaCmd) -> Unit, modifier: Modifier = Modifier, compact: Boolean = false) {
    val c = Hub.colors
    GlassCard(modifier.testTag("now_playing_card"), accent = Color(0xFFB45CFF)) {
        Column(Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                AlbumArt(np, if (compact) 60.dp else 76.dp)
                Column(Modifier.weight(1f)) {
                    Text(np.title, style = Hub.type.body.copy(fontWeight = FontWeight.ExtraBold, fontSize = 19.sp), color = c.textStrong,
                        maxLines = 1, overflow = TextOverflow.Ellipsis)
                    np.artist?.let {
                        Text(it, style = Hub.type.caption.copy(fontSize = 14.sp), color = c.muted, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
                if (!compact) MediaButton(AaIcon.PREVIOUS, R.string.hub_aa_previous, "media_previous", primary = false) { onCmd(MediaCmd.PREVIOUS) }
                MediaButton(if (np.playing) AaIcon.PAUSE else AaIcon.PLAY, R.string.hub_aa_play_pause, "media_play_pause", primary = true) {
                    onCmd(MediaCmd.PLAY_PAUSE)
                }
                if (!compact) MediaButton(AaIcon.NEXT, R.string.hub_aa_next, "media_next", primary = false) { onCmd(MediaCmd.NEXT) }
            }
            val pos = np.positionMs
            val dur = np.durationMs
            if (pos != null && dur != null && dur > 0) {
                val f = (pos.toFloat() / dur).coerceIn(0f, 1f)
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(clock(pos), style = Hub.type.caption.copy(fontSize = 12.sp), color = c.muted)
                    Box(Modifier.weight(1f).height(5.dp).clip(RoundedCornerShape(3.dp)).background(Color.White.copy(alpha = 0.10f))) {
                        Box(Modifier.fillMaxWidth(f).height(5.dp).clip(RoundedCornerShape(3.dp))
                            .background(Brush.horizontalGradient(listOf(c.accent2, c.accent1))))
                    }
                    Text(clock(dur), style = Hub.type.caption.copy(fontSize = 12.sp), color = c.muted)
                }
            }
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
    val m = Modifier.size(size).shadow(10.dp, shape, ambientColor = Color(0xFFB45CFF), spotColor = Color(0xFFB45CFF)).clip(shape)
    if (art != null) {
        Image(art.asImageBitmap(), null, m, contentScale = ContentScale.Crop)
    } else {
        Box(m.background(Brush.linearGradient(listOf(Color(0xFFFF4D8D), Color(0xFF8B5CF6), Color(0xFF3B82F6)))),
            contentAlignment = Alignment.Center) { AaGlyph(AaIcon.NOTE, Color.White, size * 0.5f) }
    }
}

@Composable
private fun MediaButton(icon: AaIcon, label: Int, tag: String, primary: Boolean, onClick: () -> Unit) {
    val description = stringResource(label)
    val c = Hub.colors
    Box(
        Modifier.size(HubDimens.MinTouch).clip(CircleShape)
            .background(if (primary) Brush.linearGradient(listOf(Color.White, Color(0xFFDDE6EE))) else Brush.linearGradient(
                listOf(Color.White.copy(alpha = 0.10f), Color.White.copy(alpha = 0.05f))))
            .hubClickable(onClick = onClick).testTag(tag).semantics { contentDescription = description },
        contentAlignment = Alignment.Center,
    ) { AaGlyph(icon, if (primary) Color(0xFF0B131C) else c.textStrong, 26.dp) }
}

/** A text arrow for a turn when Maps sent no icon (kept for plain-text uses such as logs). */
internal fun turnArrow(instruction: String): String = when (turnIcon(instruction)) {
    AaIcon.U_TURN -> "↶"
    AaIcon.TURN_LEFT -> "↰"
    AaIcon.TURN_RIGHT -> "↱"
    else -> "↑"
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
