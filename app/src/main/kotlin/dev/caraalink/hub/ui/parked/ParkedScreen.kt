package dev.caraalink.hub.ui.parked

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.absoluteOffset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.AbsoluteAlignment
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import dev.caraalink.R
import dev.caraalink.hub.core.HubNavigator
import dev.caraalink.hub.core.HubServices
import dev.caraalink.hub.core.ParkingSpot
import dev.caraalink.hub.ui.rememberHubNow
import dev.caraalink.hub.ui.theme.Hub
import dev.caraalink.hub.ui.theme.HubDimens
import dev.caraalink.hub.ui.theme.HubGlass
import dev.caraalink.hub.ui.theme.HubIcon
import dev.caraalink.hub.ui.theme.HubIcons
import dev.caraalink.hub.ui.theme.HubThemes
import dev.caraalink.hub.ui.theme.localDigits
import dev.caraalink.hub.ui.trips.ClayTile
import dev.caraalink.hub.ui.trips.darkStreets

/**
 * Shown when the car is unplugged: the whole screen is the dark map with the spot's pin, and a glass card
 * says the place was saved. The phone gets the same as a notification that opens Maps.
 */
@Composable
fun ParkedScreen(@Suppress("UNUSED_PARAMETER") nav: HubNavigator) {
    val spot by HubServices.parking.last.collectAsState(initial = null)
    val c = Hub.colors
    val red = HubThemes.TileVideo
    Box(Modifier.fillMaxSize().testTag("hub_parked")) {
        Canvas(Modifier.fillMaxSize().testTag("parked_map")) {
            darkStreets(parks = true)
            // Soft vignette toward the edges.
            drawRect(Brush.radialGradient(
                listOf(androidx.compose.ui.graphics.Color.Transparent, androidx.compose.ui.graphics.Color.Black.copy(alpha = 0.55f)),
                center = Offset(size.width / 2, size.height * 0.4f), radius = size.width * 0.75f,
            ))
            if (spot != null) {
                // Soft drop shadow under the clay pin (PLAN §8 row 19).
                val p = Offset(size.width * 0.48f, size.height * 0.36f)
                drawCircle(
                    Brush.radialGradient(
                        listOf(androidx.compose.ui.graphics.Color.Black.copy(alpha = 0.55f), androidx.compose.ui.graphics.Color.Transparent),
                        center = p.copy(y = p.y - 50.dp.toPx()), radius = 90.dp.toPx(),
                    ),
                    90.dp.toPx(), p.copy(y = p.y - 50.dp.toPx()),
                )
            }
        }
        if (spot != null) {
            // The pin icon, centred on the spot drawn above (48 % across, 36 % down; icon tip at the spot).
            BoxWithConstraints(Modifier.fillMaxSize(), contentAlignment = AbsoluteAlignment.TopLeft) {
                // absoluteOffset: the canvas is never mirrored, so place the icon in the same left-to-right space.
                // Big clay pin (~150 dp), tip on the spot; the line pin only if the art is missing.
                HubIcon(
                    HubIcons.Pin, tint = red, size = 150.dp,
                    modifier = Modifier.absoluteOffset(x = maxWidth * 0.48f - 75.dp, y = maxHeight * 0.36f - 138.dp).testTag("parked_pin"),
                )
            }
        }
        // Paid-parking meter (FEATURES-v3 F4), beside the pin.
        ParkMeterCard(
            Modifier.align(Alignment.TopEnd).padding(HubDimens.ScreenPadding).width(420.dp).height(390.dp),
        )
        HubGlass(
            Modifier.align(Alignment.BottomCenter).fillMaxWidth().padding(HubDimens.ScreenPadding).height(176.dp),
        ) {
            val s = spot
            Row(Modifier.fillMaxSize().padding(horizontal = 28.dp), verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(22.dp)) {
                ClayTile("car", HubIcons.Car, androidx.compose.ui.graphics.Color.White.copy(alpha = 0.06f), size = 86.dp, radius = 22.dp)
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    if (s == null) {
                        Text(stringResource(R.string.hub_parked_none), style = Hub.type.title, color = c.textStrong)
                    } else {
                        Text(stringResource(R.string.hub_parked_saved), style = Hub.type.title, color = c.textStrong)
                        Text(
                            localDigits(listOfNotNull(s.label, stringResource(R.string.hub_parked_since, ago(s))).joinToString(" • ")),
                            style = Hub.type.body, color = c.accent2, modifier = Modifier.testTag("parked_label"),
                        )
                    }
                    Text(stringResource(R.string.hub_parked_hint), style = Hub.type.caption, color = c.label)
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
