package dev.caraalink.hub.ui.home

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import dev.caraalink.R
import dev.caraalink.hub.core.HubNavigator
import dev.caraalink.hub.core.HubScreen
import dev.caraalink.hub.core.HubServices
import dev.caraalink.hub.core.PrayerName
import dev.caraalink.hub.ui.LocalHubSettings
import dev.caraalink.hub.ui.rememberHubNow
import dev.caraalink.hub.ui.theme.Hub
import dev.caraalink.hub.ui.theme.HubCard
import dev.caraalink.hub.ui.theme.HubThemes
import dev.caraalink.hub.ui.theme.Pill
import dev.caraalink.hub.ui.theme.SpeedGauge
import dev.caraalink.hub.ui.theme.Tile
import dev.caraalink.hub.ui.theme.localDigits
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.roundToInt

/**
 * Entry point for Home (WS2 builds the full prototype layout). Keep the signature: HubRoot calls it.
 * This WS0 version already has the real skeleton: gauge, clock, next prayer, weather and a working dock.
 */
@Composable
fun HomeScreen(nav: HubNavigator) {
    val settings = LocalHubSettings.current
    val locale = LocalConfiguration.current.locales[0] ?: Locale.getDefault()
    val drive by HubServices.drive.state.collectAsState()
    val next by HubServices.prayer.next.collectAsState()
    val today by HubServices.prayer.today.collectAsState()
    val weather by HubServices.weather.weather.collectAsState()

    val now = rememberHubNow()

    Column(
        Modifier.fillMaxSize().padding(22.dp).testTag("hub_home"),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Row(Modifier.fillMaxWidth().weight(1f), horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            // Speed: tap for the big speedometer.
            HubCard(Modifier.width(330.dp).fillMaxHeight(), onClick = { nav.go(HubScreen.SPEEDO) },
                contentAlignment = Alignment.Center) {
                SpeedGauge(drive.speedKmh, settings.speedLimitKmh, 290.dp)
            }
            // Clock, dates, next prayer.
            Column(
                Modifier.weight(1f).fillMaxHeight(),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center,
            ) {
                Text(
                    localDigits(now.format(DateTimeFormatter.ofPattern("h:mm", Locale.US))),
                    style = Hub.type.clock, color = Hub.colors.textStrong, modifier = Modifier.testTag("hub_clock"),
                )
                Text(
                    localDigits(now.format(DateTimeFormatter.ofPattern("EEEE d MMMM", locale))),
                    style = Hub.type.heading, color = Hub.colors.text,
                )
                today?.let { Text(localDigits(it.hijri), style = Hub.type.body, color = Hub.colors.muted) }
                Spacer(Modifier.height(18.dp))
                next?.let { p ->
                    Pill(onClick = { nav.go(HubScreen.PRAYER) }) {
                        Text("🕌", style = Hub.type.body)
                        Text(prayerLabel(p.name), style = Hub.type.body, color = Hub.colors.textStrong)
                        Text(
                            localDigits(p.at.format(DateTimeFormatter.ofPattern("h:mm", Locale.US))),
                            style = Hub.type.body, color = Hub.colors.accent2,
                        )
                    }
                }
            }
            // Weather.
            HubCard(Modifier.width(360.dp).fillMaxHeight(), contentAlignment = Alignment.Center) {
                weather?.let { w ->
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(weatherIcon(w.code), style = Hub.type.headline)
                        Text(localDigits("${w.tempC}°"), style = Hub.type.display, color = Hub.colors.textStrong)
                        Text(localDigits("${w.maxC}° / ${w.minC}°"), style = Hub.type.body, color = Hub.colors.muted)
                        w.city?.let { Text(it, style = Hub.type.label, color = Hub.colors.subtle) }
                    }
                }
            }
        }
        // Trip strip.
        HubCard(Modifier.fillMaxWidth().height(64.dp), contentAlignment = Alignment.Center) {
            Text(
                stringResource(
                    R.string.hub_trip_today,
                    localDigits(String.format(Locale.US, "%.1f", drive.tripKm)),
                    localDigits(drive.tripMinutes.roundToInt().toString()),
                ),
                style = Hub.type.body, color = Hub.colors.text,
            )
        }
        // Dock: Android Auto first, then the five screens.
        Row(Modifier.fillMaxWidth().height(112.dp), horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            Tile("🚗", stringResource(R.string.hub_tile_aa), Hub.colors.aaTile, { nav.openAndroidAuto() },
                Modifier.weight(1.6f).fillMaxHeight(), tag = "tile_aa")
            Tile("🗺", stringResource(R.string.hub_tile_trips), HubThemes.TileTrips, { nav.go(HubScreen.TRIPS) },
                Modifier.weight(1f).fillMaxHeight(), tag = "tile_trips")
            Tile("🕌", stringResource(R.string.hub_tile_prayer), HubThemes.TilePrayer, { nav.go(HubScreen.PRAYER) },
                Modifier.weight(1f).fillMaxHeight(), tag = "tile_prayer")
            Tile("▶", stringResource(R.string.hub_tile_video), HubThemes.TileVideo, { nav.go(HubScreen.VIDEO) },
                Modifier.weight(1f).fillMaxHeight(), tag = "tile_video")
            Tile("🔧", stringResource(R.string.hub_tile_maint), HubThemes.TileMaint, { nav.go(HubScreen.MAINT) },
                Modifier.weight(1f).fillMaxHeight(), tag = "tile_maint")
            Tile("⛽", stringResource(R.string.hub_tile_fuel), HubThemes.TileFuel, { nav.go(HubScreen.FUEL) },
                Modifier.weight(1f).fillMaxHeight(), tag = "tile_fuel")
        }
    }
}

@Composable
private fun prayerLabel(name: PrayerName): String = stringResource(
    when (name) {
        PrayerName.FAJR -> R.string.hub_prayer_fajr
        PrayerName.SUNRISE -> R.string.hub_prayer_sunrise
        PrayerName.DHUHR -> R.string.hub_prayer_dhuhr
        PrayerName.ASR -> R.string.hub_prayer_asr
        PrayerName.MAGHRIB -> R.string.hub_prayer_maghrib
        PrayerName.ISHA -> R.string.hub_prayer_isha
    },
)

/** WMO weather code (Open-Meteo) to a simple symbol. */
private fun weatherIcon(code: Int): String = when (code) {
    0 -> "☀"
    1, 2, 3 -> "⛅"
    45, 48 -> "🌫"
    in 51..67, in 80..82 -> "🌧"
    in 71..77, 85, 86 -> "❄"
    in 95..99 -> "⛈"
    else -> "☁"
}
