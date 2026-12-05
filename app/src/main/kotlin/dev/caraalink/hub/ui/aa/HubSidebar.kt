package dev.caraalink.hub.ui.aa

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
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
import dev.caraalink.hub.ui.theme.HubDimens
import dev.caraalink.hub.ui.theme.localDigits
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import java.util.Locale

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

/** Clock and dates, speed ring and limit sign, next turn, now playing, next prayer, and Home at the bottom. */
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
    Box(
        modifier.fillMaxSize()
            .background(Brush.verticalGradient(listOf(c.backgroundTop, c.background, c.backgroundBottom)))
            .background(Brush.radialGradient(listOf(c.accent2.copy(alpha = 0.16f), Color.Transparent),
                center = Offset(400f, 0f), radius = 700f)),
    ) {
        // A thin lit edge where the sidebar meets Android Auto.
        Box(Modifier.align(androidx.compose.ui.AbsoluteAlignment.TopLeft).width(1.dp).fillMaxHeight().background(
            Brush.verticalGradient(listOf(Color.Transparent, c.accent2.copy(alpha = 0.55f), Color.Transparent)),
        ))
        Column(
            Modifier.fillMaxSize().padding(14.dp).testTag("aa_sidebar"),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            GlassCard(Modifier.fillMaxWidth(), accent = c.accent2) {
                Column(Modifier.fillMaxWidth().padding(vertical = 10.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(
                        localDigits(now.format(DateTimeFormatter.ofPattern("h:mm", Locale.US))),
                        style = Hub.type.display.copy(fontSize = 60.sp, lineHeight = 64.sp, fontWeight = FontWeight.ExtraBold),
                        color = c.textStrong,
                        modifier = Modifier.testTag("aa_sidebar_clock"),
                    )
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(localDigits(now.format(DateTimeFormatter.ofPattern("EEEE d MMM", locale))),
                            style = Hub.type.caption.copy(fontSize = 14.sp), color = c.text, maxLines = 1)
                        today?.let {
                            Text(
                                localDigits(hijriNoYear(it.hijri)), style = Hub.type.caption.copy(fontSize = 13.sp, fontWeight = FontWeight.Bold),
                                color = c.accent2, maxLines = 1, overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.clip(RoundedCornerShape(20.dp)).background(c.accent2.copy(alpha = 0.14f))
                                    .padding(horizontal = 10.dp, vertical = 1.dp),
                            )
                        }
                    }
                }
            }
            val over = drive.speedKmh > limitKmh
            GlassCard(Modifier.fillMaxWidth(), accent = if (over) c.hot else c.accent1) {
                Row(
                    Modifier.fillMaxWidth().padding(horizontal = 18.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Box(Modifier.testTag("aa_sidebar_speed")) {
                        SpeedRing(drive.speedKmh, limitKmh, 104.dp, showUnit = true, unit = stringResource(R.string.hub_aa_kmh))
                    }
                    Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        LimitSign(limitKmh, 60.dp, alert = over)
                        Text(stringResource(R.string.hub_aa_limit_label), style = Hub.type.caption.copy(fontSize = 13.sp),
                            color = if (over) c.hot else c.muted)
                    }
                }
            }
            step?.let { NavStepCard(it, Modifier.fillMaxWidth(), compact = true) }
            nowPlaying?.let { NowPlayingCard(it, onMedia, Modifier.fillMaxWidth(), compact = true) }
            next?.let { p ->
                GlassCard(Modifier.fillMaxWidth()) {
                    Row(
                        Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        IconBadge(AaIcon.MOSQUE, c.accent2)
                        Column(Modifier.weight(1f)) {
                            Text(prayerLabel(p.name), style = Hub.type.label.copy(fontSize = 17.sp), color = c.textStrong)
                            Text(countdown(now, p.at), style = Hub.type.caption.copy(fontSize = 13.sp, lineHeight = 15.sp), color = c.muted)
                        }
                        Text(localDigits(p.at.format(DateTimeFormatter.ofPattern("h:mm", Locale.US))),
                            style = Hub.type.heading.copy(fontSize = 24.sp, fontWeight = FontWeight.ExtraBold), color = c.accent2)
                    }
                }
            }
            Spacer(Modifier.weight(1f))
            HomeButton(onHome, Modifier.fillMaxWidth().height(HubDimens.MinTouch + 4.dp))
        }
    }
}
