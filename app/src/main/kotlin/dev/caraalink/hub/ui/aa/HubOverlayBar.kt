package dev.caraalink.hub.ui.aa

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import dev.caraalink.R
import dev.caraalink.hub.core.HubServices
import dev.caraalink.hub.core.PrayerTime
import dev.caraalink.hub.ui.LocalHubSettings
import dev.caraalink.hub.ui.rememberHubNow
import dev.caraalink.hub.ui.theme.Hub
import dev.caraalink.hub.ui.theme.HubDimens
import dev.caraalink.hub.ui.theme.hubClickable
import dev.caraalink.hub.ui.theme.localDigits
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.roundToInt

/** The floating bar over Android Auto (full_bar layout), fed from [HubServices]. */
@Composable
fun HubOverlayBar(onHome: () -> Unit, modifier: Modifier = Modifier) {
    val drive by HubServices.drive.state.collectAsState()
    val next by HubServices.prayer.next.collectAsState()
    HubOverlayBarContent(
        speedKmh = drive.speedKmh, limitKmh = LocalHubSettings.current.speedLimitKmh, now = rememberHubNow(),
        next = next, onHome = onHome, modifier = modifier,
    )
}

/**
 * Speed · time · next prayer · Home, in a dark capsule at the top centre. The capsule takes every touch that
 * lands on it (so AA under it never gets half a tap); anything outside it goes to Android Auto.
 */
@Composable
fun HubOverlayBarContent(
    speedKmh: Float,
    limitKmh: Int,
    now: ZonedDateTime,
    next: PrayerTime?,
    onHome: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val c = Hub.colors
    val shape = RoundedCornerShape(AaLayouts.BAR_HEIGHT_DP.dp)
    val over = speedKmh > limitKmh
    Row(
        modifier.height(AaLayouts.BAR_HEIGHT_DP.dp).clip(shape)
            .background(Color(0xE6101820)).border(1.dp, c.cardBorder, shape)
            .pointerInput(Unit) { detectTapGestures { } }
            .padding(start = 26.dp, end = 6.dp)
            .testTag("aa_overlay_bar"),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(18.dp),
    ) {
        Row(verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(
                localDigits(speedKmh.roundToInt().toString()), style = Hub.type.heading.copy(fontWeight = FontWeight.ExtraBold),
                color = if (over) c.hot else c.textStrong, modifier = Modifier.testTag("aa_bar_speed"),
            )
            Text(stringResource(R.string.hub_aa_kmh), style = Hub.type.caption, color = c.muted)
        }
        Divider()
        Text(
            localDigits(now.format(DateTimeFormatter.ofPattern("h:mm", Locale.US))),
            style = Hub.type.heading.copy(fontWeight = FontWeight.ExtraBold), color = c.textStrong,
        )
        if (next != null) {
            Divider()
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("🕌", style = Hub.type.body)
                Text(prayerLabel(next.name), style = Hub.type.body, color = c.text)
                Text(localDigits(next.at.format(DateTimeFormatter.ofPattern("h:mm", Locale.US))),
                    style = Hub.type.body, color = c.accent2)
            }
        }
        Divider()
        HomeButton(onHome, Modifier.height(HubDimens.MinTouch - 4.dp))
    }
}

@Composable
private fun Divider() {
    Box(Modifier.width(1.dp).height(30.dp).background(Hub.colors.cardBorder))
}

/** The Hub's Home button around Android Auto: theme AA colour, at least the car's touch size. */
@Composable
fun HomeButton(onClick: () -> Unit, modifier: Modifier = Modifier) {
    Box(
        modifier.clip(RoundedCornerShape(40.dp)).background(Hub.colors.aaTile)
            .hubClickable(onClick = onClick).testTag("aa_home")
            .padding(horizontal = 26.dp),
        contentAlignment = Alignment.Center,
    ) {
        Row(Modifier.fillMaxHeight(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("⌂", style = Hub.type.body, color = Color.White)
            Text(stringResource(R.string.hub_aa_home), style = Hub.type.body.copy(fontWeight = FontWeight.Bold), color = Color.White)
        }
    }
}
