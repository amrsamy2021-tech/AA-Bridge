package dev.caraalink.hub.ui.aa

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.AbsoluteAlignment
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.caraalink.hub.core.DriveState
import dev.caraalink.hub.core.HubServices
import dev.caraalink.hub.core.MediaCmd
import dev.caraalink.hub.core.NowPlaying
import dev.caraalink.hub.core.PrayerDay
import dev.caraalink.hub.ui.LocalHubSettings
import dev.caraalink.hub.ui.rememberHubNow
import dev.caraalink.hub.ui.theme.tightLine
import dev.caraalink.hub.ui.theme.Hub
import dev.caraalink.hub.ui.theme.HubBackground
import dev.caraalink.hub.ui.theme.HubGlass
import dev.caraalink.hub.ui.theme.SpeedGauge
import dev.caraalink.hub.ui.theme.glow
import dev.caraalink.hub.ui.theme.localDigits
import dev.caraalink.hub.ui.theme.numerals
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import java.util.Locale

/** The split layout's right-hand column, fed from [HubServices]. */
@Composable
fun HubSidebar(onHome: () -> Unit, modifier: Modifier = Modifier) {
    val drive by HubServices.drive.state.collectAsState()
    val today by HubServices.prayer.today.collectAsState()
    val np by HubServices.media.nowPlaying.collectAsState()
    HubSidebarContent(
        drive = drive, limitKmh = LocalHubSettings.current.speedLimitKmh, now = rememberHubNow(), today = today,
        nowPlaying = np, onMedia = HubServices.media::send, onHome = onHome, modifier = modifier,
    )
}

/** Clock with dates, the cockpit speed gauge, now playing, and Home (PLAN §9 split target). */
@Composable
fun HubSidebarContent(
    drive: DriveState,
    limitKmh: Int,
    now: ZonedDateTime,
    today: PrayerDay?,
    nowPlaying: NowPlaying?,
    onMedia: (MediaCmd) -> Unit,
    onHome: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val c = Hub.colors
    val locale = LocalConfiguration.current.locales[0] ?: Locale.getDefault()
    Box(modifier.fillMaxSize()) {
        HubBackground(Modifier.fillMaxSize())
        // Where the sidebar meets Android Auto: a dark seam with a faint lit edge.
        Box(Modifier.align(AbsoluteAlignment.TopLeft).width(1.dp).fillMaxHeight().background(
            Brush.verticalGradient(listOf(Color.Transparent, Color.White.copy(alpha = 0.10f), Color.Transparent)),
        ))
        Column(
            Modifier.fillMaxSize().padding(18.dp).testTag("aa_sidebar"),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            HubGlass(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                Column(Modifier.padding(top = 10.dp, bottom = 14.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(
                        now.format(DateTimeFormatter.ofPattern("h:mm", Locale.US)),
                        style = Hub.type.clock.copy(fontSize = 84.sp, lineHeight = 90.sp).numerals().glow(c.accent2.copy(alpha = 0.30f)),
                        modifier = Modifier.tightLine(76.dp).testTag("aa_sidebar_clock"),
                    )
                    val date = now.format(DateTimeFormatter.ofPattern("EEEE", locale)) + (today?.let { " " + hijriNoYear(it.hijri) } ?: "")
                    Text(localDigits(date), style = Hub.type.label.copy(fontSize = 16.sp), color = c.label,
                        maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
            HubGlass(Modifier.fillMaxWidth().testTag("aa_sidebar_speed"), contentAlignment = Alignment.Center) {
                SpeedGauge(drive.speedKmh, limitKmh, 196.dp, Modifier.padding(vertical = 12.dp), intro = true)
            }
            nowPlaying?.let { NowPlayingCard(it, onMedia, Modifier.fillMaxWidth(), compact = true) }
            HomeButton(onHome, Modifier.fillMaxWidth().height(64.dp))
            Spacer(Modifier.weight(1f))
        }
    }
}
