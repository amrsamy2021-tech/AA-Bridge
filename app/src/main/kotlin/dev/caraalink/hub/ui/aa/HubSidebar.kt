package dev.caraalink.hub.ui.aa

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.absolutePadding
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.AbsoluteAlignment
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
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
import dev.caraalink.hub.core.DriveState
import dev.caraalink.hub.core.HubServices
import dev.caraalink.hub.core.MediaCmd
import dev.caraalink.hub.core.NowPlaying
import dev.caraalink.hub.core.PrayerDay
import dev.caraalink.hub.core.PrayerTime
import dev.caraalink.hub.ui.LocalHubSettings
import dev.caraalink.hub.ui.eq.EqButton
import dev.caraalink.hub.ui.road.RadarPinButton
import dev.caraalink.hub.ui.road.rememberSpeedLimitKmh
import dev.caraalink.hub.ui.prayer.prayerClock
import dev.caraalink.hub.ui.rememberHubNow
import dev.caraalink.hub.ui.speedo.GaugeNight
import dev.caraalink.hub.ui.speedo.SpeedoStyle
import dev.caraalink.hub.ui.speedo.StyledSpeedGauge
import dev.caraalink.hub.ui.theme.Hub
import dev.caraalink.hub.ui.theme.HubBackground
import dev.caraalink.hub.ui.theme.HubGlass
import dev.caraalink.hub.ui.theme.HubGlyph
import dev.caraalink.hub.ui.theme.HubGlyphIcon
import dev.caraalink.hub.ui.theme.SpeedGauge
import dev.caraalink.hub.ui.theme.glow
import dev.caraalink.hub.ui.theme.localDigits
import dev.caraalink.hub.ui.theme.numerals
import dev.caraalink.hub.ui.theme.tightLine
import java.time.Duration
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import java.util.Locale

/** The split layout's right-hand column, fed from [HubServices]. */
@Composable
fun HubSidebar(
    onHome: () -> Unit,
    modifier: Modifier = Modifier,
    onSwitchLayout: (() -> Unit)? = null,
    aaSide: AaSplitSide = AaSplitSide.AA_LEFT,
    onSwapSides: (() -> Unit)? = null,
) {
    val drive by HubServices.drive.state.collectAsState()
    val today by HubServices.prayer.today.collectAsState()
    val np by HubServices.media.nowPlaying.collectAsState()
    val next by HubServices.prayer.next.collectAsState()
    val context = LocalContext.current
    val prefs = remember(context) { PreferenceManager.getDefaultSharedPreferences(context) }
    // The same speedometer the user picked on the phone (PLAN §8 rows 12 and 16).
    val style = remember(prefs) { SpeedoStyle.of(prefs.getString(SpeedoStyle.PREF, null)) }
    val now = rememberHubNow()
    HubSidebarContent(
        drive = drive, limitKmh = rememberSpeedLimitKmh(), now = now, today = today,
        nowPlaying = np, onMedia = HubServices.media::send, onHome = onHome, modifier = modifier,
        next = next, gaugeStyle = style, onSwitchLayout = onSwitchLayout, aaSide = aaSide, onSwapSides = onSwapSides,
        gaugeBrightness = GaugeNight.brightness(today, now, prefs.getFloat(GaugeNight.PREF, GaugeNight.DEFAULT)),
    )
}

/**
 * Split target (PLAN §8 row 16, premium/aa_split.png): clock with dates, the user's speedometer style,
 * now playing, the next prayer with minutes left, and a neutral glass Home pinned to the bottom.
 */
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
    next: PrayerTime? = null,
    gaugeStyle: SpeedoStyle = SpeedoStyle.COCKPIT,
    gaugeBrightness: Float = 1f,
    onSwitchLayout: (() -> Unit)? = null,
    aaSide: AaSplitSide = AaSplitSide.AA_LEFT,
    onSwapSides: (() -> Unit)? = null,
) {
    val c = Hub.colors
    val aaOnLeft = aaSide == AaSplitSide.AA_LEFT
    val locale = LocalConfiguration.current.locales[0] ?: Locale.getDefault()
    Box(modifier.fillMaxSize()) {
        HubBackground(Modifier.fillMaxSize())
        // Where the sidebar meets Android Auto: a dark seam with a faint lit edge.
        Box(Modifier.align(if (aaOnLeft) AbsoluteAlignment.TopLeft else AbsoluteAlignment.TopRight).width(1.dp).fillMaxHeight().background(
            Brush.verticalGradient(listOf(Color.Transparent, Color.White.copy(alpha = 0.10f), Color.Transparent)),
        ))
        Column(
            // On the right, the sidebar keeps clear of the car panel's overscan (AaLayouts.SAFE_RIGHT_DP); on the
            // left, Android Auto's frame does.
            Modifier.fillMaxSize().absolutePadding(
                left = 18.dp, top = 18.dp, right = (18 + if (aaOnLeft) AaLayouts.SAFE_RIGHT_DP else 0).dp, bottom = 18.dp,
            )
                .testTag("aa_sidebar"),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            HubGlass(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                Column(Modifier.padding(top = 8.dp, bottom = 10.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(
                        now.format(DateTimeFormatter.ofPattern("h:mm", Locale.US)),
                        style = Hub.type.clock.copy(fontSize = 48.sp, lineHeight = 52.sp).numerals().glow(c.accent2.copy(alpha = 0.30f)),
                        modifier = Modifier.tightLine(46.dp).testTag("aa_sidebar_clock"),
                    )
                    val date = now.format(DateTimeFormatter.ofPattern("EEEE", locale)) + (today?.let { " " + hijriNoYear(it.hijri) } ?: "")
                    Text(localDigits(date), style = Hub.type.label.copy(fontSize = 16.sp), color = c.label,
                        maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                // Swap sides with Android Auto (PLAN §8 row 29), in the card's corner away from the clock digits.
                onSwapSides?.let {
                    Box(Modifier.align(Alignment.TopStart).padding(8.dp)) {
                        GlyphButton("⇄", R.string.hub_aa_split_swap, "aa_split_swap", size = 40.dp, onClick = it)
                    }
                }
            }
            HubGlass(Modifier.fillMaxWidth().testTag("aa_sidebar_speed"), contentAlignment = Alignment.Center) {
                StyledSpeedGauge(gaugeStyle, drive.speedKmh, limitKmh, 240.dp, Modifier.padding(vertical = 8.dp),
                    intro = true, faceBrightness = gaugeBrightness)
                // Save a speed camera here (WS7), in the gauge card's free corner so the bottom row keeps its room.
                if (LocalHubSettings.current.camerasOn) {
                    Box(Modifier.align(Alignment.TopEnd).padding(8.dp)) { RadarPinButton(height = 48.dp) }
                }
            }
            nowPlaying?.let { NowPlayingCard(it, onMedia, Modifier.fillMaxWidth(), compact = true) }
            next?.let { NextPrayerCard(it, now, Modifier.fillMaxWidth()) }
            Spacer(Modifier.weight(1f))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                HomeButton(onHome, Modifier.weight(1f).heightIn(min = 58.dp).height(58.dp), radius = 22.dp, neutral = true)
                EqButton(height = 58.dp, showLabel = false)
                onSwitchLayout?.let { LayoutSwitchButton(toSplit = false, onClick = it, size = 58.dp) }
            }
        }
    }
}

/** Clay prayer icon, "المغرب 4:57 م" over "الصلاة الجاية", minutes left in green on the far side. */
@Composable
private fun NextPrayerCard(p: PrayerTime, now: ZonedDateTime, modifier: Modifier = Modifier) {
    val c = Hub.colors
    val mins = Duration.between(now, p.at).toMinutes().coerceAtLeast(0)
    HubGlass(modifier.testTag("aa_sidebar_prayer")) {
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            HubGlyphIcon(HubGlyph.PRAYER, size = 44.dp, tint = c.accent2)
            Column(Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(prayerLabel(p.name), style = Hub.type.body.copy(fontWeight = FontWeight.Bold, fontSize = 18.sp),
                        color = c.textStrong, maxLines = 1)
                    Text(prayerClock(p.at), style = Hub.type.body.copy(fontWeight = FontWeight.SemiBold, fontSize = 17.sp),
                        color = c.textStrong, maxLines = 1)
                }
                Text(stringResource(R.string.hub_aa_next_prayer), style = Hub.type.label.copy(fontSize = 13.sp), color = c.label)
            }
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(localDigits(mins.toString()), style = Hub.type.number.copy(fontSize = 26.sp, lineHeight = 28.sp),
                    color = c.go, modifier = Modifier.tightLine(28.dp).testTag("aa_sidebar_prayer_min"))
                Text(stringResource(R.string.hub_aa_min_word), style = Hub.type.caption.copy(fontSize = 12.sp), color = c.label)
            }
        }
    }
}
