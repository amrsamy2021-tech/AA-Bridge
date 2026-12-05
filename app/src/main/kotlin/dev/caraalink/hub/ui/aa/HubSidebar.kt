package dev.caraalink.hub.ui.aa

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.caraalink.R
import dev.caraalink.hub.core.DriveState
import dev.caraalink.hub.core.HubServices
import dev.caraalink.hub.core.MediaCmd
import dev.caraalink.hub.core.NavStep
import dev.caraalink.hub.core.NowPlaying
import dev.caraalink.hub.core.PrayerDay
import dev.caraalink.hub.core.PrayerTime
import dev.caraalink.hub.ui.LocalHubSettings
import dev.caraalink.hub.ui.rememberHubNow
import dev.caraalink.hub.ui.theme.Hub
import dev.caraalink.hub.ui.theme.HubCard
import dev.caraalink.hub.ui.theme.HubDimens
import dev.caraalink.hub.ui.theme.localDigits
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.roundToInt

/** The split layout's right-hand column, fed from [HubServices]. */
@Composable
fun HubSidebar(onHome: () -> Unit, modifier: Modifier = Modifier) {
    val drive by HubServices.drive.state.collectAsState()
    val next by HubServices.prayer.next.collectAsState()
    val today by HubServices.prayer.today.collectAsState()
    val np by HubServices.media.nowPlaying.collectAsState()
    val step by HubServices.nav.step.collectAsState()
    HubSidebarContent(
        drive = drive, limitKmh = LocalHubSettings.current.speedLimitKmh, now = rememberHubNow(), today = today,
        next = next, nowPlaying = np, step = step, onMedia = HubServices.media::send, onHome = onHome, modifier = modifier,
    )
}

/** Clock and dates, speed, next turn, now playing, next prayer, and Home at the bottom. */
@Composable
fun HubSidebarContent(
    drive: DriveState,
    limitKmh: Int,
    now: ZonedDateTime,
    today: PrayerDay?,
    next: PrayerTime?,
    nowPlaying: NowPlaying?,
    step: NavStep?,
    onMedia: (MediaCmd) -> Unit,
    onHome: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val c = Hub.colors
    val locale = LocalConfiguration.current.locales[0] ?: Locale.getDefault()
    Column(
        modifier.fillMaxSize().background(c.background).padding(16.dp).testTag("aa_sidebar"),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        HubCard(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
            Column(Modifier.padding(vertical = 12.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Text(
                    localDigits(now.format(DateTimeFormatter.ofPattern("h:mm", Locale.US))),
                    style = Hub.type.display.copy(fontSize = 64.sp), color = c.textStrong,
                    modifier = Modifier.testTag("aa_sidebar_clock"),
                )
                val date = now.format(DateTimeFormatter.ofPattern("EEEE", locale)) + (today?.let { " ${it.hijri}" } ?: "")
                Text(localDigits(date), style = Hub.type.caption, color = c.muted, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
        val over = drive.speedKmh > limitKmh
        HubCard(Modifier.fillMaxWidth(), borderColor = if (over) c.hot else null) {
            Row(
                Modifier.fillMaxWidth().padding(horizontal = 22.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(16.dp, Alignment.CenterHorizontally),
            ) {
                Text(
                    localDigits(drive.speedKmh.roundToInt().toString()), style = Hub.type.display,
                    color = if (over) c.hot else c.textStrong, modifier = Modifier.testTag("aa_sidebar_speed"),
                )
                Column {
                    Text(stringResource(R.string.hub_aa_kmh), style = Hub.type.label, color = c.muted)
                    Text(stringResource(R.string.hub_aa_limit, localDigits(limitKmh.toString())),
                        style = Hub.type.caption, color = if (over) c.hot else c.muted)
                }
            }
        }
        step?.let { NavStepCard(it, Modifier.fillMaxWidth(), compact = true) }
        nowPlaying?.let { NowPlayingCard(it, onMedia, Modifier.fillMaxWidth(), compact = true) }
        next?.let { p ->
            HubCard(Modifier.fillMaxWidth()) {
                Row(
                    Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text("🕌 " + prayerLabel(p.name), style = Hub.type.body, color = c.text)
                    Text(localDigits(p.at.format(DateTimeFormatter.ofPattern("h:mm", Locale.US))),
                        style = Hub.type.body, color = c.accent2)
                }
            }
        }
        Spacer(Modifier.weight(1f))
        HomeButton(onHome, Modifier.fillMaxWidth().height(HubDimens.MinTouch + 8.dp))
    }
}
