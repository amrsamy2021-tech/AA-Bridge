package dev.caraalink.hub.ui.travel

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import dev.caraalink.R
import dev.caraalink.hub.travel.LoadState
import dev.caraalink.hub.travel.RoadSky
import dev.caraalink.hub.travel.RoadWeather
import dev.caraalink.hub.travel.RoadWeatherClient
import dev.caraalink.hub.travel.RouteMath
import dev.caraalink.hub.travel.TravelView
import dev.caraalink.hub.ui.theme.Hub
import dev.caraalink.hub.ui.theme.HubGlass
import dev.caraalink.hub.ui.theme.HubIcon
import dev.caraalink.hub.ui.theme.HubIcons
import dev.caraalink.hub.ui.theme.clayRes
import dev.caraalink.hub.ui.theme.tightLine

/** "الجو على طريقك": up to four places, each with the forecast for the hour the car gets there. Fog and rain in colour. */
@Composable
internal fun WeatherCard(v: TravelView, modifier: Modifier) {
    val c = Hub.colors
    HubGlass(modifier.testTag("travel_weather")) {
        Column(Modifier.fillMaxSize().padding(horizontal = 18.dp, vertical = 12.dp)) {
            Text(stringResource(R.string.hub_tr_weather), style = Hub.type.caption, color = c.label, modifier = Modifier.tightLine(22.dp))
            val list = v.weather
            if (list.isEmpty()) {
                val msg = when {
                    v.mapsOnly -> R.string.hub_tr_needs_dest
                    v.weatherState == LoadState.LOADING -> R.string.hub_tr_weather_loading
                    else -> R.string.hub_tr_weather_offline
                }
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Text(stringResource(msg), style = Hub.type.caption, color = c.label, maxLines = 2)
                }
                return@Column
            }
            Row(Modifier.fillMaxWidth().weight(1f).padding(top = 4.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                list.take(4).forEach { w -> WeatherPlace(w, v, Modifier.weight(1f)) }
            }
        }
    }
}

@Composable
private fun WeatherPlace(w: RoadWeather, v: TravelView, modifier: Modifier) {
    val c = Hub.colors
    val sky = w.sky
    Column(modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.SpaceEvenly) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            SkyGlyph(sky, 28.dp)
            Text(" ${w.tempC}°", style = Hub.type.body, color = c.textStrong, modifier = Modifier.tightLine(30.dp))
        }
        Text(
            stringResource(skyText(sky)), style = Hub.type.label, maxLines = 1, modifier = Modifier.tightLine(24.dp),
            color = when (sky) {
                RoadSky.FOG -> c.warn
                RoadSky.RAIN -> RAIN_BLUE
                RoadSky.STORM -> c.hot
                else -> c.subtle
            },
        )
        val label = w.label ?: v.route?.let { r ->
            val km = RouteMath.roadM(r, w.alongM) / 1000 - v.hereM / 1000
            stringResource(R.string.hub_tr_after_km, TravelFormat.roundKm(km.coerceAtLeast(0.0)))
        }.orEmpty()
        Text(label, style = Hub.type.caption, color = c.label, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.tightLine(22.dp))
    }
}

private fun skyText(s: RoadSky): Int = when (s) {
    RoadSky.CLEAR -> R.string.hub_tr_sky_clear
    RoadSky.PARTLY -> R.string.hub_tr_sky_partly
    RoadSky.CLOUDY -> R.string.hub_tr_sky_cloudy
    RoadSky.FOG -> R.string.hub_tr_sky_fog
    RoadSky.RAIN -> R.string.hub_tr_sky_rain
    RoadSky.STORM -> R.string.hub_tr_sky_storm
}

/** Clay weather art (sun, partly cloudy, cloud, rain) when shipped, else the line icon. */
@Composable
private fun SkyGlyph(sky: RoadSky, size: Dp) {
    val (name, icon) = skyArt(sky)
    val ctx = LocalContext.current
    val res = remember(name) { clayRes(ctx, name) }
    if (res != 0) Image(painterResource(res), null, Modifier.size(size))
    else HubIcon(icon, tint = if (RoadWeatherClient.isWarning(sky)) Hub.colors.warn else Hub.colors.text, size = size)
}

private fun skyArt(sky: RoadSky): Pair<String, ImageVector> = when (sky) {
    RoadSky.CLEAR -> "sun" to HubIcons.Sun
    RoadSky.PARTLY -> "partly_cloudy" to HubIcons.PartlyCloudy
    RoadSky.CLOUDY, RoadSky.FOG -> "cloud" to HubIcons.Cloud
    RoadSky.RAIN, RoadSky.STORM -> "rain" to HubIcons.Rain
}

private val RAIN_BLUE = Color(0xFF60A5FA)
