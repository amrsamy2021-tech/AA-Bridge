package dev.caraalink.hub.ui.parked

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import dev.caraalink.R
import dev.caraalink.hub.core.HubNavigator
import dev.caraalink.hub.core.HubServices
import dev.caraalink.hub.core.ParkingSpot
import dev.caraalink.hub.ui.rememberHubNow
import dev.caraalink.hub.ui.theme.Hub
import dev.caraalink.hub.ui.theme.HubCard
import dev.caraalink.hub.ui.theme.HubDimens
import dev.caraalink.hub.ui.theme.localDigits
import dev.caraalink.hub.ui.trips.ScreenHeader
import java.util.Locale

/** Where the car was left: a pin card with the place and how long ago. The phone gets the same as a notification. */
@Composable
fun ParkedScreen(nav: HubNavigator) {
    val spot by HubServices.parking.last.collectAsState(initial = null)
    Column(Modifier.fillMaxSize().padding(HubDimens.ScreenPadding).testTag("hub_parked")) {
        ScreenHeader(stringResource(R.string.hub_title_parked), onBack = { nav.back() })
        Row(Modifier.fillMaxSize().padding(top = 14.dp), horizontalArrangement = Arrangement.spacedBy(HubDimens.Gap)) {
            HubCard(Modifier.weight(1f).fillMaxHeight().testTag("parked_map")) { PinMap(spot != null) }
            HubCard(Modifier.width(470.dp).fillMaxHeight(), contentAlignment = Alignment.Center) {
                val s = spot
                Column(Modifier.padding(28.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    if (s == null) {
                        Text(stringResource(R.string.hub_parked_none), style = Hub.type.heading, color = Hub.colors.text)
                    } else {
                        Text("🅿  " + stringResource(R.string.hub_parked_here), style = Hub.type.title, color = Hub.colors.textStrong)
                        s.label?.let { Text(it, style = Hub.type.heading, color = Hub.colors.accent2, modifier = Modifier.testTag("parked_label")) }
                        Text(stringResource(R.string.hub_parked_since, ago(s)), style = Hub.type.body, color = Hub.colors.text)
                        Text(localDigits(String.format(Locale.US, "%.5f, %.5f", s.lat, s.lon)), style = Hub.type.label,
                            color = Hub.colors.muted)
                    }
                    Text(stringResource(R.string.hub_parked_hint), style = Hub.type.label, color = Hub.colors.subtle,
                        textAlign = TextAlign.Start)
                }
            }
        }
    }
}

@Composable
private fun ago(s: ParkingSpot): String {
    val min = ((rememberHubNow().toInstant().toEpochMilli() - s.atMs) / 60_000).coerceAtLeast(0)
    return when {
        min < 2 -> stringResource(R.string.hub_parked_ago_now)
        min < 60 -> stringResource(R.string.hub_parked_ago_min, localDigits(min.toString()))
        else -> stringResource(R.string.hub_parked_ago_h, localDigits((min / 60).toString()))
    }
}

/** Street-grid card with a big pin in the middle. */
@Composable
private fun PinMap(hasSpot: Boolean) {
    val c = Hub.colors
    Box(Modifier.fillMaxSize()) {
        Canvas(Modifier.fillMaxSize()) {
            val grid = c.textStrong.copy(alpha = 0.05f)
            for (i in 1..4) drawLine(grid, Offset(size.width * i / 5f, 0f), Offset(size.width * i / 5f + 30f, size.height), 16f)
            for (i in 1..2) drawLine(grid, Offset(0f, size.height * i / 3f), Offset(size.width, size.height * i / 3f - 26f), 16f)
            if (!hasSpot) return@Canvas
            val cx = size.width / 2; val cy = size.height / 2
            drawCircle(c.accent2.copy(alpha = 0.15f), 120f, Offset(cx, cy + 40f))
            drawCircle(c.accent2.copy(alpha = 0.25f), 60f, Offset(cx, cy + 40f))
            val pin = Path().apply {
                moveTo(cx, cy + 40f)
                cubicTo(cx - 70f, cy - 30f, cx - 60f, cy - 120f, cx, cy - 120f)
                cubicTo(cx + 60f, cy - 120f, cx + 70f, cy - 30f, cx, cy + 40f)
                close()
            }
            drawPath(pin, c.hot)
            drawCircle(c.background, 22f, Offset(cx, cy - 66f))
        }
    }
}
