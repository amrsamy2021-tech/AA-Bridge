package dev.caraalink.hub.ui.waiting

import android.graphics.BitmapFactory
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.preference.PreferenceManager
import dev.caraalink.R
import dev.caraalink.hub.calc.Ws2Prefs
import dev.caraalink.hub.core.HubNavigator
import dev.caraalink.hub.core.HubScreen
import dev.caraalink.hub.core.HubServices
import dev.caraalink.hub.core.MediaCmd
import dev.caraalink.hub.core.NowPlaying
import dev.caraalink.hub.ui.theme.tightLine
import dev.caraalink.hub.ui.prayer.countdownWords
import dev.caraalink.hub.ui.prayer.prayerLabel
import dev.caraalink.hub.ui.rememberHubNow
import dev.caraalink.hub.ui.theme.Hub
import dev.caraalink.hub.ui.theme.HubBackground
import dev.caraalink.hub.ui.theme.OnDarkSurface
import dev.caraalink.hub.ui.theme.HubGlass
import dev.caraalink.hub.ui.theme.HubIcon
import dev.caraalink.hub.ui.theme.HubIcons
import dev.caraalink.hub.ui.theme.HubThemes
import dev.caraalink.hub.ui.theme.glow
import dev.caraalink.hub.ui.theme.numerals
import dev.caraalink.hub.ui.theme.HubDimens
import dev.caraalink.hub.ui.theme.Pill
import dev.caraalink.hub.ui.theme.hubClickable
import dev.caraalink.hub.ui.theme.bidiIsolate
import dev.caraalink.hub.ui.theme.localDigits
import java.io.File
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Waiting mode, while Android Auto is not up yet: a photo picked on the phone (or the theme wash), a big
 * clock, today's dates, the next prayer and a now-playing mini bar. Tap anywhere for Home. A lock screen over a
 * photo, so it stays in the dark look by day too.
 */
@Composable
fun WaitingScreen(nav: HubNavigator) = OnDarkSurface { WaitingContent(nav) }

@Composable
private fun WaitingContent(nav: HubNavigator) {
    val ctx = LocalContext.current
    val locale = LocalConfiguration.current.locales[0] ?: Locale.getDefault()
    val photoPath = remember { Ws2Prefs.read(PreferenceManager.getDefaultSharedPreferences(ctx)).waitingPhoto }
    val photo by produceState<ImageBitmap?>(null, photoPath) { value = loadPhoto(photoPath) }
    val today by HubServices.prayer.today.collectAsState()
    val next by HubServices.prayer.next.collectAsState()
    val playing by HubServices.media.nowPlaying.collectAsState()
    val now = rememberHubNow()
    val c = Hub.colors

    Box(
        Modifier.fillMaxSize().testTag("hub_waiting")
            .clickable(remember { MutableInteractionSource() }, indication = null) { nav.go(HubScreen.HOME) },
    ) {
        photo?.let { Image(it, null, Modifier.fillMaxSize().testTag("waiting_photo"), contentScale = ContentScale.Crop) }
            ?: HubBackground(Modifier.fillMaxSize())
        Box(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(Color.Black.copy(alpha = 0.15f), Color.Black.copy(alpha = 0.65f)))))

        Column(Modifier.align(Alignment.Center).padding(bottom = 150.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Text(
                now.format(DateTimeFormatter.ofPattern("h:mm", Locale.US)),
                style = Hub.type.clock.copy(fontSize = 190.sp).numerals().glow(c.accent2.copy(alpha = 0.3f)), modifier = Modifier.tightLine(172.dp).testTag("waiting_clock"),
            )
            Text(
                localDigits(now.format(DateTimeFormatter.ofPattern("EEEE d MMMM", locale))) +
                    (today?.let { "  •  " + bidiIsolate(localDigits(it.hijri)) } ?: ""),
                style = Hub.type.heading.copy(fontWeight = FontWeight.SemiBold), color = Color.White.copy(alpha = 0.9f),
            )
            Spacer(Modifier.height(18.dp))
            next?.let { p ->
                Pill(accent = HubThemes.TilePrayer) {
                    HubIcon(HubIcons.Mosque, tint = c.accent2, size = 26.dp)
                    Text(
                        stringResource(R.string.hub_waiting_next, prayerLabel(p.name), countdownWords(now, p.at)),
                        style = Hub.type.body, color = Color.White,
                    )
                }
            }
        }
        Column(Modifier.align(Alignment.BottomCenter).padding(bottom = 22.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            playing?.let { MiniPlayer(it) }
            Spacer(Modifier.height(12.dp))
            Text(stringResource(R.string.hub_note_waiting), style = Hub.type.caption, color = Color.White.copy(alpha = 0.7f))
        }
    }
}

@Composable
private fun MiniPlayer(np: NowPlaying) {
    val c = Hub.colors
    HubGlass(Modifier.width(640.dp).height(88.dp).testTag("waiting_now_playing"), radius = HubDimens.CardRadiusSmall) {
        Row(Modifier.padding(horizontal = 12.dp).align(Alignment.CenterStart), verticalAlignment = Alignment.CenterVertically) {
            val art = remember(np.art) { np.art?.asImageBitmap() }
            Box(Modifier.size(60.dp).clip(RoundedCornerShape(12.dp)).background(Brush.linearGradient(listOf(c.accent1, c.accent2))),
                contentAlignment = Alignment.Center) {
                if (art != null) Image(art, null, Modifier.size(60.dp), contentScale = ContentScale.Crop) else HubIcon(HubIcons.Music, tint = Color.White, size = 30.dp)
            }
            Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f)) {
                Text(np.title, style = Hub.type.body, color = Color.White, maxLines = 1, overflow = TextOverflow.Ellipsis)
                np.artist?.let { Text(it, style = Hub.type.caption, color = c.subtle, maxLines = 1, overflow = TextOverflow.Ellipsis) }
            }
            MediaButton(if (np.playing) HubIcons.Pause else HubIcons.Play, "waiting_play_pause") { HubServices.media.send(MediaCmd.PLAY_PAUSE) }
            MediaButton(HubIcons.Next, "waiting_next") { HubServices.media.send(MediaCmd.NEXT) }
        }
    }
}

@Composable
private fun MediaButton(icon: androidx.compose.ui.graphics.vector.ImageVector, tag: String, onClick: () -> Unit) {
    Box(Modifier.size(HubDimens.MinTouch).testTag(tag).hubClickable(onClick = onClick), contentAlignment = Alignment.Center) {
        HubIcon(icon, tint = Color.White, size = 30.dp)
    }
}

private suspend fun loadPhoto(path: String): ImageBitmap? = if (path.isBlank()) null else withContext(Dispatchers.IO) {
    runCatching {
        val f = File(path).takeIf { it.canRead() } ?: return@runCatching null
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(f.path, bounds)
        var sample = 1
        while (bounds.outWidth / (sample * 2) >= 1280 && bounds.outHeight / (sample * 2) >= 720) sample *= 2
        BitmapFactory.decodeFile(f.path, BitmapFactory.Options().apply { inSampleSize = sample })?.asImageBitmap()
    }.getOrNull()
}
