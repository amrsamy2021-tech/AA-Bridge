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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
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
import dev.caraalink.hub.ui.road.rememberSpeedLimitKmh
import dev.caraalink.hub.ui.eq.EqButton
import dev.caraalink.hub.guest.GuestMode
import dev.caraalink.hub.ui.guest.GuestChip
import dev.caraalink.hub.ui.messages.MessagesBadge
import dev.caraalink.hub.ui.voice.VoiceMicButton
import dev.caraalink.hub.ui.LocalHubClock
import dev.caraalink.hub.ui.LocalHubSettings
import dev.caraalink.hub.ui.wallet.AlertCount
import dev.caraalink.hub.ui.wallet.walletAlertCount
import dev.caraalink.hub.ui.aa.NavStepCard
import dev.caraalink.hub.ui.prayer.countdownWords
import dev.caraalink.hub.ui.prayer.prayerClock
import dev.caraalink.hub.ui.prayer.prayerLabel
import dev.caraalink.hub.ui.prayer.qiblaLine
import dev.caraalink.hub.ui.rememberHubNow
import dev.caraalink.hub.ui.theme.CompassDial
import dev.caraalink.hub.ui.theme.Hub
import dev.caraalink.hub.ui.theme.HubDimens
import dev.caraalink.hub.ui.theme.HubGlass
import dev.caraalink.hub.ui.theme.HubGlyph
import dev.caraalink.hub.ui.theme.HubGlyphIcon
import dev.caraalink.hub.ui.theme.HubIcon
import dev.caraalink.hub.ui.theme.HubIcons
import dev.caraalink.hub.ui.theme.HubPrimaryButton
import dev.caraalink.hub.ui.theme.HubThemes
import dev.caraalink.hub.ui.theme.LiveDot
import dev.caraalink.hub.ui.theme.Pill
import dev.caraalink.hub.ui.theme.SpeedGauge
import dev.caraalink.hub.ui.theme.tightLine
import dev.caraalink.hub.ui.theme.Tile
import dev.caraalink.hub.ui.theme.glow
import dev.caraalink.hub.ui.theme.hubClickable
import dev.caraalink.hub.ui.theme.bidiIsolate
import dev.caraalink.hub.ui.theme.localDigits
import dev.caraalink.hub.ui.theme.numerals
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.roundToInt

/**
 * Home, "Night cockpit" (PLAN §9, premium/home.png): status bar; instrument gauge | clock, dates, next prayer,
 * trip strip | weather and qibla (the next turn replaces qibla while navigating); glossy Android Auto button and
 * five glass tiles. Keep the signature: HubRoot calls it.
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
    val c = Hub.colors

    Column(
        Modifier.fillMaxSize().padding(horizontal = 24.dp, vertical = 12.dp).testTag("hub_home"),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        StatusBar(weather?.city, nav)
        Row(Modifier.fillMaxWidth().weight(1f), horizontalArrangement = Arrangement.spacedBy(18.dp)) {
            // Speed: tap for the big speedometer.
            HubGlass(
                Modifier.width(340.dp).fillMaxHeight().testTag("home_speed"),
                onClick = { nav.go(HubScreen.SPEEDO) }, contentAlignment = Alignment.Center,
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    // The road's own limit when the offline data knows it (WS7), else the setting.
                    val limit = rememberSpeedLimitKmh()
                    SpeedGauge(drive.speedKmh, limit, 316.dp, intro = true)
                    LimitChip(limit)
                }
            }
            Column(Modifier.weight(1f).fillMaxHeight(), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                Column(
                    Modifier.fillMaxWidth().weight(1f),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center,
                ) {
                    // The clock block takes what is left after the pill, so the pill always keeps its 64 dp.
                    Column(Modifier.weight(1f, fill = false), horizontalAlignment = Alignment.CenterHorizontally) {
                        ClockBlock(now, today)
                    }
                    Spacer(Modifier.height(16.dp))
                    next?.let { p ->
                        // The 64 dp touch box is its own clickable around the pill.
                        Box(
                            Modifier.heightIn(min = HubDimens.MinTouch).testTag("home_next_prayer").hubClickable { nav.go(HubScreen.PRAYER) },
                            contentAlignment = Alignment.Center,
                        ) {
                            Pill(Modifier.heightIn(min = 60.dp), accent = HubThemes.TilePrayer) {
                                HubIcon(HubIcons.Mosque, tint = c.accent2, size = 26.dp)
                                Text(prayerLabel(p.name), style = Hub.type.body, color = c.textStrong)
                                Text(prayerClock(p.at), style = Hub.type.body.copy(fontWeight = FontWeight.ExtraBold), color = c.textStrong)
                                Box(Modifier.width(1.dp).height(24.dp).background(c.cardBorder))
                                Text(stringResource(R.string.hub_left), style = Hub.type.label, color = c.label)
                                Text(countdownWords(now, p.at), style = Hub.type.body.copy(fontWeight = FontWeight.ExtraBold), color = c.go)
                            }
                        }
                    }
                }
                TripStrip(drive, per100, settings.fuelPriceEgpPerL)
            }
            Column(Modifier.width(350.dp).fillMaxHeight(), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                WeatherCard(weather, now, Modifier.fillMaxWidth().weight(1f))
                val s = step
                // WS3's lit next-turn card while navigating, else the qibla.
                if (s != null) {
                    Box(Modifier.fillMaxWidth().weight(1f).testTag("home_nav").hubClickable { nav.openAndroidAuto() }) {
                        NavStepCard(s, Modifier.fillMaxSize(), compact = true)
                    }
                } else QiblaCard(today, Modifier.fillMaxWidth().weight(1f), onClick = { nav.go(HubScreen.PRAYER) })
            }
        }
        Dock(nav)
    }
}

@Composable
private fun StatusBar(city: String?, nav: HubNavigator) {
    val c = Hub.colors
    val battery = rememberBatteryPercent()
    Row(Modifier.fillMaxWidth().height(32.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(stringResource(R.string.hub_car_name), style = Hub.type.label.copy(fontWeight = FontWeight.ExtraBold), color = c.textStrong)
        Spacer(Modifier.width(8.dp))
        LiveDot()
        Text(stringResource(R.string.hub_status_connected), style = Hub.type.caption, color = c.label)
        Spacer(Modifier.width(14.dp))
        GuestChip() // WS8: guest mode on; tap for the PIN pad
        Spacer(Modifier.weight(1f))
        // WS8: driving-mode badge and the voice assistant's mic.
        MessagesBadge { nav.go(HubScreen.MESSAGES) }
        if (LocalHubSettings.current.voiceOn) {
            VoiceMicButton({ nav.go(HubScreen.VOICE) }, size = 32.dp)
            Spacer(Modifier.width(18.dp))
        }
        // Equalizer (PLAN §8 row 28, WS4): opens the sheet over the Hub. Hidden for guests (FEATURES-v3 F13).
        if (!GuestMode.active.collectAsState().value) EqButton()
        Spacer(Modifier.width(22.dp))
        Text("USB", style = Hub.type.caption, color = c.label)
        Spacer(Modifier.width(6.dp))
        HubIcon(HubIcons.Link, tint = c.label, size = 16.dp)
        if (city != null) {
            Spacer(Modifier.width(22.dp))
            Text(city, style = Hub.type.caption.copy(fontSize = 17.sp), color = c.subtle)
        }
        if (battery != null) {
            Spacer(Modifier.width(22.dp))
            Text(localDigits("$battery%"), style = Hub.type.caption.copy(fontWeight = FontWeight.Bold), color = c.text)
        }
    }
}

/** Phone battery level; null when unknown (tests). */
@Composable
private fun rememberBatteryPercent(): Int? {
    val ctx = LocalContext.current
    val minute = LocalHubClock.current.millis() / 60_000
    return remember(minute) { batteryPercent(ctx) }
}

private fun batteryPercent(ctx: Context): Int? = runCatching {
    ctx.getSystemService(BatteryManager::class.java)?.getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY)
}.getOrNull()?.takeIf { it in 1..100 }

/** "تنبيه السرعة" with the limit in a white disc ringed in red, as on a road sign. */
@Composable
private fun LimitChip(limit: Int) {
    val c = Hub.colors
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        Box(
            Modifier.size(42.dp).clip(CircleShape).background(Color.White).border(4.dp, c.hot, CircleShape),
            contentAlignment = Alignment.Center,
        ) { Text(localDigits(limit.toString()), style = Hub.type.label.copy(fontWeight = FontWeight.ExtraBold), color = Color(0xFF111111)) }
        Text(stringResource(R.string.hub_speed_alert), style = Hub.type.label, color = c.label)
    }
}

@Composable
private fun ClockBlock(now: ZonedDateTime, today: PrayerDay?) {
    val locale = LocalConfiguration.current.locales[0] ?: Locale.getDefault()
    val c = Hub.colors
    // All numbers are Western digits (0-9), Arabic UI included.
    Text(
        now.format(DateTimeFormatter.ofPattern("h:mm", Locale.US)),
        style = Hub.type.clock.numerals().glow(c.accent2.copy(alpha = 0.3f)),
        modifier = Modifier.tightLine(136.dp).testTag("hub_clock"),
    )
    Spacer(Modifier.height(8.dp))
    Text(
        localDigits(now.format(DateTimeFormatter.ofPattern("EEEE d MMMM yyyy", locale))),
        style = Hub.type.heading.copy(fontWeight = FontWeight.Normal), color = c.text,
    )
    today?.let {
        Text(
            bidiIsolate(localDigits(it.hijri)) + " " + stringResource(R.string.hub_hijri_suffix),
            style = Hub.type.body.copy(fontWeight = FontWeight.Normal), color = c.accent2, modifier = Modifier.testTag("home_hijri"),
        )
    }
}

@Composable
private fun TripStrip(drive: DriveState, per100: Float?, pricePerL: Float) {
    val cost = per100?.let { drive.tripKm * it / 100f * pricePerL }
    HubGlass(Modifier.fillMaxWidth().height(104.dp).testTag("home_trip"), radius = HubDimens.CardRadiusSmall) {
        Row(Modifier.fillMaxSize().padding(vertical = 14.dp), verticalAlignment = Alignment.CenterVertically) {
            Stat(localDigits(String.format(Locale.US, "%.1f", drive.tripKm)), stringResource(R.string.hub_trip_km))
            Divider()
            Stat(stringResource(R.string.hub_unit_min, localDigits(drive.tripMinutes.roundToInt().toString())), stringResource(R.string.hub_trip_time))
            Divider()
            Stat(localDigits(drive.tripMaxKmh.roundToInt().toString()), stringResource(R.string.hub_trip_max))
            Divider()
            Stat(cost?.let { stringResource(R.string.hub_unit_egp, localDigits(it.roundToInt().toString())) } ?: "—",
                stringResource(R.string.hub_trip_cost))
        }
    }
}

@Composable
private fun RowScope.Stat(value: String, label: String) {
    Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(value, style = Hub.type.number.copy(fontSize = 34.sp).numerals(), maxLines = 1, modifier = Modifier.tightLine(38.dp))
        Text(label, style = Hub.type.caption.copy(fontWeight = FontWeight.SemiBold), color = Hub.colors.label, maxLines = 1)
    }
}

@Composable
private fun Divider() {
    Box(Modifier.width(1.dp).fillMaxHeight().background(Hub.colors.cardBorder))
}

@Composable
private fun WeatherCard(w: Weather?, now: ZonedDateTime, modifier: Modifier) {
    val c = Hub.colors
    HubGlass(modifier.testTag("home_weather")) {
        if (w == null) {
            Text(stringResource(R.string.hub_weather_none), style = Hub.type.body, color = c.label, modifier = Modifier.align(Alignment.Center))
            return@HubGlass
        }
        Column(Modifier.fillMaxSize().padding(horizontal = 26.dp, vertical = 18.dp), verticalArrangement = Arrangement.Center) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(localDigits("${w.tempC}°"), style = Hub.type.number.copy(fontSize = 72.sp).numerals())
                Spacer(Modifier.weight(1f))
                WeatherIcon(w.code)
            }
            Spacer(Modifier.height(6.dp))
            Text(weatherText(w.code), style = Hub.type.heading, color = c.textStrong)
            Text(
                stringResource(R.string.hub_weather_maxmin, localDigits(w.maxC.toString()), localDigits(w.minC.toString())),
                style = Hub.type.caption.copy(fontSize = 16.sp), color = c.label,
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

/** WMO code → line icon, sun in warm yellow, clouds in soft white. */
@Composable
private fun WeatherIcon(code: Int) {
    val sun = Color(0xFFFFC44D)
    val cloud = Color(0xFFDCE6EE)
    val (icon: ImageVector, tint: Color) = when (code) {
        0 -> HubIcons.Sun to sun
        1, 2 -> HubIcons.PartlyCloudy to sun
        in 51..67, in 80..82, in 95..99 -> HubIcons.Rain to cloud
        else -> HubIcons.Cloud to cloud
    }
    HubIcon(icon, tint = tint, size = 64.dp, modifier = Modifier.testTag("weather_icon"))
}

@Composable
private fun QiblaCard(today: PrayerDay?, modifier: Modifier, onClick: () -> Unit) {
    val c = Hub.colors
    val deg = today?.qiblaDeg ?: return
    HubGlass(modifier.testTag("home_qibla"), onClick = onClick) {
        Row(Modifier.fillMaxSize().padding(horizontal = 24.dp, vertical = 14.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(stringResource(R.string.hub_qibla), style = Hub.type.heading.copy(fontWeight = FontWeight.ExtraBold), color = c.textStrong)
                Text(qiblaLine(deg), style = Hub.type.label.copy(fontWeight = FontWeight.Normal), color = c.label)
            }
            CompassDial(deg, 128.dp)
        }
    }
}

@Composable
private fun Dock(nav: HubNavigator) {
    Row(Modifier.fillMaxWidth().height(108.dp), horizontalArrangement = Arrangement.spacedBy(14.dp)) {
        HubPrimaryButton(
            onClick = { nav.openAndroidAuto() }, color = Hub.colors.aaTile,
            modifier = Modifier.weight(1.75f).fillMaxHeight().testTag("tile_aa"),
        ) {
            Column(Modifier.weight(1f), horizontalAlignment = Alignment.Start) {
                Text(stringResource(R.string.hub_tile_aa), style = Hub.type.heading.copy(fontWeight = FontWeight.ExtraBold), color = Color.White)
                Text(stringResource(R.string.hub_aa_sub), style = Hub.type.caption.copy(fontWeight = FontWeight.SemiBold), color = Color.White.copy(alpha = 0.8f))
            }
            HubGlyphIcon(HubGlyph.AA, size = 34.dp)
        }
        Tile(HubGlyph.TRIPS, stringResource(R.string.hub_tile_trips), HubThemes.TileTrips, { nav.go(HubScreen.TRIPS) },
            Modifier.weight(1f).fillMaxHeight(), tag = "tile_trips")
        Tile(HubGlyph.PRAYER, stringResource(R.string.hub_tile_prayer), HubThemes.TilePrayer, { nav.go(HubScreen.PRAYER) },
            Modifier.weight(1f).fillMaxHeight(), tag = "tile_prayer")
        Tile(HubGlyph.VIDEO, stringResource(R.string.hub_tile_video), HubThemes.TileVideo, { nav.go(HubScreen.VIDEO) },
            Modifier.weight(1f).fillMaxHeight(), tag = "tile_video")
        Tile(HubGlyph.MAINT, stringResource(R.string.hub_tile_maint), HubThemes.TileMaint, { nav.go(HubScreen.MAINT) },
            Modifier.weight(1f).fillMaxHeight(), tag = "tile_maint")
        Tile(HubGlyph.FUEL, stringResource(R.string.hub_tile_fuel), HubThemes.TileFuel, { nav.go(HubScreen.FUEL) },
            Modifier.weight(1f).fillMaxHeight(), tag = "tile_fuel")
        // FEATURES-v3 F5: car wallet, with a red count when a paper is about to expire.
        if (LocalHubSettings.current.walletOn) {
            val alerts = walletAlertCount()
            val badge: (@Composable () -> Unit)? = if (alerts > 0) { { AlertCount(alerts) } } else null
            Tile(HubGlyph.WALLET, stringResource(R.string.hub_tile_wallet), Color(0xFFEAB308), { nav.go(HubScreen.WALLET) },
                Modifier.weight(1f).fillMaxHeight(), tag = "tile_wallet", badge = badge)
        }
    }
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
