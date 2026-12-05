package dev.caraalink.hub.ui.home

import android.content.Context
import android.os.BatteryManager
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.caraalink.R
import dev.caraalink.hub.calc.WeatherClient
import dev.caraalink.hub.core.DriveState
import dev.caraalink.hub.core.HubNavigator
import dev.caraalink.hub.core.HubScreen
import dev.caraalink.hub.core.HubServices
import dev.caraalink.hub.core.NavStep
import dev.caraalink.hub.core.PrayerDay
import dev.caraalink.hub.core.Weather
import dev.caraalink.hub.ui.LocalHubClock
import dev.caraalink.hub.ui.LocalHubSettings
import dev.caraalink.hub.ui.prayer.QiblaCompass
import dev.caraalink.hub.ui.prayer.countdown
import dev.caraalink.hub.ui.prayer.makkahLine
import dev.caraalink.hub.ui.prayer.prayerClock
import dev.caraalink.hub.ui.prayer.prayerLabel
import dev.caraalink.hub.ui.prayer.qiblaLine
import dev.caraalink.hub.ui.prayer.tight
import dev.caraalink.hub.ui.rememberHubNow
import dev.caraalink.hub.ui.theme.Hub
import dev.caraalink.hub.ui.theme.HubCard
import dev.caraalink.hub.ui.theme.HubDimens
import dev.caraalink.hub.ui.theme.HubThemes
import dev.caraalink.hub.ui.theme.Pill
import dev.caraalink.hub.ui.theme.SpeedGauge
import dev.caraalink.hub.ui.theme.Tile
import dev.caraalink.hub.ui.theme.hubClickable
import dev.caraalink.hub.ui.theme.localDigits
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.roundToInt

/**
 * Home, laid out as the prototype's dashboard: status bar; speed gauge | clock, dates, next prayer, trip
 * strip | weather and qibla (the next turn replaces qibla while navigating); dock of six tiles.
 * Keep the signature: HubRoot calls it.
 */
@Composable
fun HomeScreen(nav: HubNavigator) {
    val settings = LocalHubSettings.current
    val drive by HubServices.drive.state.collectAsState()
    val next by HubServices.prayer.next.collectAsState()
    val today by HubServices.prayer.today.collectAsState()
    val weather by HubServices.weather.weather.collectAsState()
    val step by HubServices.nav.step.collectAsState()
    val per100 by HubServices.fuel.litersPer100.collectAsState(initial = null)
    val now = rememberHubNow()

    Column(
        Modifier.fillMaxSize().padding(horizontal = 22.dp, vertical = 14.dp).testTag("hub_home"),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        StatusBar(weather?.city)
        Row(Modifier.fillMaxWidth().weight(1f), horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            // Speed: tap for the big speedometer.
            HubCard(
                Modifier.width(350.dp).fillMaxHeight().testTag("home_speed"),
                onClick = { nav.go(HubScreen.SPEEDO) }, contentAlignment = Alignment.Center,
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    SpeedGauge(drive.speedKmh, settings.speedLimitKmh, 290.dp)
                    LimitChip(settings.speedLimitKmh)
                }
            }
            Column(Modifier.weight(1f).fillMaxHeight(), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                Column(
                    Modifier.fillMaxWidth().weight(1f),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center,
                ) {
                    ClockBlock(now, today)
                    Spacer(Modifier.height(14.dp))
                    next?.let { p ->
                        // The touch target (≥64 dp, its own clickable) wraps the pill, so the hit area never depends on the pill's padding.
                        Box(
                            Modifier.heightIn(min = HubDimens.MinTouch).testTag("home_next_prayer").hubClickable { nav.go(HubScreen.PRAYER) },
                            contentAlignment = Alignment.Center,
                        ) {
                        Pill(Modifier.heightIn(min = HubDimens.MinTouch)) {
                            Text("🕌", style = Hub.type.body)
                            Text(prayerLabel(p.name), style = Hub.type.body, color = Hub.colors.textStrong)
                            Text(prayerClock(p.at), style = Hub.type.body.copy(fontWeight = FontWeight.ExtraBold), color = Hub.colors.textStrong)
                            Text("• " + stringResource(R.string.hub_left), style = Hub.type.label, color = Hub.colors.muted)
                            Text(countdown(now, p.at), style = Hub.type.body.copy(fontWeight = FontWeight.ExtraBold), color = Hub.colors.accent1)
                        }
                        }
                    }
                }
                TripStrip(drive, per100, settings.fuelPriceEgpPerL)
            }
            Column(Modifier.width(370.dp).fillMaxHeight(), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                WeatherCard(weather, now, Modifier.fillMaxWidth().weight(1f))
                val s = step
                if (s != null) NavCard(s, Modifier.fillMaxWidth().weight(1f), onClick = { nav.openAndroidAuto() })
                else QiblaCard(today, drive, Modifier.fillMaxWidth().weight(1f), onClick = { nav.go(HubScreen.PRAYER) })
            }
        }
        Dock(nav)
    }
}

@Composable
private fun StatusBar(city: String?) {
    val c = Hub.colors
    val battery = rememberBatteryPercent()
    Row(Modifier.fillMaxWidth().height(34.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(stringResource(R.string.hub_car_name), style = Hub.type.label.copy(fontWeight = FontWeight.ExtraBold), color = c.textStrong)
        Spacer(Modifier.width(14.dp))
        Box(Modifier.size(10.dp).clip(CircleShape).background(c.go))
        Spacer(Modifier.width(8.dp))
        Text(stringResource(R.string.hub_status_connected), style = Hub.type.caption, color = c.muted)
        Spacer(Modifier.weight(1f))
        if (city != null) Text(city, style = Hub.type.caption.copy(fontSize = 17.sp), color = c.subtle)
        if (battery != null) {
            Spacer(Modifier.width(18.dp))
            Text(localDigits("🔋 $battery%"), style = Hub.type.caption, color = c.subtle)
        }
    }
}

/** Phone battery level; null when unknown (tests). */
@Composable
private fun rememberBatteryPercent(): Int? {
    val ctx = LocalContext.current
    val clock = LocalHubClock.current
    val minute = clock.millis() / 60_000
    return remember(minute) { batteryPercent(ctx) }
}

private fun batteryPercent(ctx: Context): Int? = runCatching {
    ctx.getSystemService(BatteryManager::class.java)?.getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY)
}.getOrNull()?.takeIf { it in 1..100 }

@Composable
private fun LimitChip(limit: Int) {
    val c = Hub.colors
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        Box(
            Modifier.size(46.dp).clip(CircleShape).border(3.dp, c.hot, CircleShape),
            contentAlignment = Alignment.Center,
        ) { Text(localDigits(limit.toString()), style = Hub.type.label, color = c.textStrong) }
        Text(stringResource(R.string.hub_speed_alert), style = Hub.type.label, color = c.subtle)
    }
}

@Composable
private fun ClockBlock(now: ZonedDateTime, today: PrayerDay?) {
    val locale = LocalConfiguration.current.locales[0] ?: Locale.getDefault()
    // The prototype keeps the big clock in Latin digits; every other number follows the UI language.
    Text(
        now.format(DateTimeFormatter.ofPattern("h:mm", Locale.US)),
        style = Hub.type.clock.tight(), color = Hub.colors.textStrong, modifier = Modifier.testTag("hub_clock"),
    )
    Text(
        localDigits(now.format(DateTimeFormatter.ofPattern("EEEE d MMMM yyyy", locale))),
        style = Hub.type.heading.copy(fontWeight = FontWeight.SemiBold), color = Hub.colors.text,
    )
    today?.let {
        Text(
            localDigits(it.hijri) + " " + stringResource(R.string.hub_hijri_suffix),
            style = Hub.type.body, color = Hub.colors.accent2, modifier = Modifier.testTag("home_hijri"),
        )
    }
}

@Composable
private fun TripStrip(drive: DriveState, per100: Float?, pricePerL: Float) {
    val avg = if (drive.tripMinutes >= 1f) drive.tripKm / (drive.tripMinutes / 60f) else 0f
    val cost = per100?.let { drive.tripKm * it / 100f * pricePerL }
    HubCard(Modifier.fillMaxWidth().height(104.dp).testTag("home_trip")) {
        Row(Modifier.fillMaxSize().padding(vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
            Stat(localDigits(String.format(Locale.US, "%.1f", drive.tripKm)), stringResource(R.string.hub_trip_km))
            Divider()
            Stat(stringResource(R.string.hub_unit_min, localDigits(drive.tripMinutes.roundToInt().toString())), stringResource(R.string.hub_trip_time))
            Divider()
            Stat(localDigits(avg.roundToInt().toString()), stringResource(R.string.hub_trip_avg))
            Divider()
            Stat(cost?.let { stringResource(R.string.hub_unit_egp, localDigits(it.roundToInt().toString())) } ?: "—",
                stringResource(R.string.hub_trip_cost))
        }
    }
}

@Composable
private fun RowScope.Stat(value: String, label: String) {
    Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
        Text(value, style = Hub.type.title.copy(fontSize = 30.sp).tight(), color = Hub.colors.textStrong, maxLines = 1)
        Text(label, style = Hub.type.caption.tight(), color = Hub.colors.muted, maxLines = 1)
    }
}

@Composable
private fun Divider() {
    Box(Modifier.width(1.dp).fillMaxHeight().background(Hub.colors.cardBorder))
}

@Composable
private fun WeatherCard(w: Weather?, now: ZonedDateTime, modifier: Modifier) {
    val c = Hub.colors
    HubCard(modifier.testTag("home_weather")) {
        if (w == null) {
            Text(stringResource(R.string.hub_weather_none), style = Hub.type.body, color = c.muted,
                modifier = Modifier.align(Alignment.Center))
            return@HubCard
        }
        Column(Modifier.fillMaxSize().padding(horizontal = 26.dp, vertical = 18.dp), verticalArrangement = Arrangement.Center) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(localDigits("${w.tempC}°"), style = Hub.type.display, color = c.textStrong)
                Spacer(Modifier.width(16.dp))
                Text(weatherIcon(w.code), fontSize = 50.sp)
            }
            Text(weatherText(w.code), style = Hub.type.heading, color = c.text)
            Text(
                stringResource(R.string.hub_weather_maxmin, localDigits(w.maxC.toString()), localDigits(w.minC.toString())),
                style = Hub.type.caption.copy(fontSize = 17.sp), color = c.muted,
            )
            val nowMs = now.toInstant().toEpochMilli()
            if (WeatherClient.isStale(w, nowMs)) {
                Text(
                    stringResource(R.string.hub_weather_age, localDigits(WeatherClient.ageMinutes(w, nowMs).toString())),
                    style = Hub.type.caption.copy(fontSize = 14.sp), color = c.warn, modifier = Modifier.testTag("weather_age"),
                )
            }
        }
    }
}

@Composable
private fun QiblaCard(today: PrayerDay?, drive: DriveState, modifier: Modifier, onClick: () -> Unit) {
    val c = Hub.colors
    val deg = today?.qiblaDeg ?: return
    val lat = drive.lat.takeIf { drive.hasFix } ?: 30.0444
    val lon = drive.lon.takeIf { drive.hasFix } ?: 31.2357
    HubCard(modifier.testTag("home_qibla"), onClick = onClick) {
        Row(Modifier.fillMaxSize().padding(horizontal = 26.dp, vertical = 16.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(stringResource(R.string.hub_qibla), style = Hub.type.heading.copy(fontWeight = FontWeight.ExtraBold), color = c.textStrong)
                Text(qiblaLine(deg), style = Hub.type.label.copy(fontWeight = FontWeight.SemiBold), color = c.subtle)
                Text(makkahLine(lat, lon), style = Hub.type.label.copy(fontWeight = FontWeight.SemiBold), color = c.subtle)
            }
            QiblaCompass(deg, 150.dp)
        }
    }
}

@Composable
private fun NavCard(s: NavStep, modifier: Modifier, onClick: () -> Unit) {
    val c = Hub.colors
    HubCard(modifier.testTag("home_nav"), onClick = onClick) {
        Column(Modifier.fillMaxSize().padding(horizontal = 26.dp, vertical = 16.dp), verticalArrangement = Arrangement.Center) {
            Text(stringResource(R.string.hub_nav_next), style = Hub.type.label, color = c.accent1)
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("↱", fontSize = 44.sp, color = c.textStrong)
                Spacer(Modifier.width(12.dp))
                Column {
                    Text(s.instruction, style = Hub.type.heading.copy(fontWeight = FontWeight.ExtraBold), color = c.textStrong,
                        maxLines = 1, overflow = TextOverflow.Ellipsis)
                    s.distance?.let { Text(localDigits(it), style = Hub.type.body, color = c.accent2) }
                }
            }
            listOfNotNull(s.street, s.eta).takeIf { it.isNotEmpty() }?.let {
                Text(localDigits(it.joinToString(" • ")), style = Hub.type.caption, color = c.muted, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}

@Composable
private fun Dock(nav: HubNavigator) {
    Row(Modifier.fillMaxWidth().height(116.dp), horizontalArrangement = Arrangement.spacedBy(14.dp)) {
        AaTile(nav, Modifier.weight(1.6f).fillMaxHeight())
        Tile("🗺", stringResource(R.string.hub_tile_trips), HubThemes.TileTrips, { nav.go(HubScreen.TRIPS) },
            Modifier.weight(1f).fillMaxHeight(), tag = "tile_trips")
        Tile("🕌", stringResource(R.string.hub_tile_prayer), HubThemes.TilePrayer, { nav.go(HubScreen.PRAYER) },
            Modifier.weight(1f).fillMaxHeight(), tag = "tile_prayer")
        Tile("▶", stringResource(R.string.hub_tile_video), HubThemes.TileVideo, { nav.go(HubScreen.VIDEO) },
            Modifier.weight(1f).fillMaxHeight(), badge = "🔒 " + stringResource(R.string.hub_parked_only), tag = "tile_video")
        Tile("🔧", stringResource(R.string.hub_tile_maint), HubThemes.TileMaint, { nav.go(HubScreen.MAINT) },
            Modifier.weight(1f).fillMaxHeight(), tag = "tile_maint")
        Tile("⛽", stringResource(R.string.hub_tile_fuel), HubThemes.TileFuel, { nav.go(HubScreen.FUEL) },
            Modifier.weight(1f).fillMaxHeight(), tag = "tile_fuel")
    }
}

/** The big Android Auto button, as in the prototype: solid theme colour, label and a ▲ badge. */
@Composable
private fun AaTile(nav: HubNavigator, modifier: Modifier) {
    HubCard(modifier.testTag("tile_aa"), onClick = { nav.openAndroidAuto() }, background = Hub.colors.aaTile,
        borderColor = Hub.colors.aaTile, contentAlignment = Alignment.Center) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(18.dp)) {
            Text(stringResource(R.string.hub_tile_aa), style = Hub.type.heading.copy(fontWeight = FontWeight.ExtraBold), color = androidx.compose.ui.graphics.Color.White)
            Box(
                Modifier.size(52.dp).clip(androidx.compose.foundation.shape.RoundedCornerShape(14.dp))
                    .background(androidx.compose.ui.graphics.Color.White.copy(alpha = 0.16f)),
                contentAlignment = Alignment.Center,
            ) { Text("▲", fontSize = 22.sp, color = androidx.compose.ui.graphics.Color.White) }
        }
    }
}

/** WMO weather code (Open-Meteo) to a symbol. */
internal fun weatherIcon(code: Int): String = when (code) {
    0 -> "☀️"
    1, 2 -> "⛅"
    3 -> "☁️"
    45, 48 -> "🌫️"
    in 51..57 -> "🌦️"
    in 61..67, in 80..82 -> "🌧️"
    in 71..77, 85, 86 -> "❄️"
    in 95..99 -> "⛈️"
    else -> "☁️"
}

@Composable
internal fun weatherText(code: Int): String = stringResource(
    when (code) {
        0 -> R.string.hub_wx_clear
        1, 2 -> R.string.hub_wx_partly
        3 -> R.string.hub_wx_cloudy
        45, 48 -> R.string.hub_wx_fog
        in 51..57 -> R.string.hub_wx_drizzle
        in 61..67, in 80..82 -> R.string.hub_wx_rain
        in 71..77, 85, 86 -> R.string.hub_wx_snow
        in 95..99 -> R.string.hub_wx_storm
        else -> R.string.hub_wx_cloudy
    },
)
