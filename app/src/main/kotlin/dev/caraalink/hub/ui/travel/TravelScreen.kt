package dev.caraalink.hub.ui.travel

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
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.preference.PreferenceManager
import dev.caraalink.R
import dev.caraalink.hub.calc.Ws2Prefs
import dev.caraalink.hub.core.HubNavigator
import dev.caraalink.hub.core.HubServices
import dev.caraalink.hub.travel.GeoPoint
import dev.caraalink.hub.travel.LoadState
import dev.caraalink.hub.travel.Place
import dev.caraalink.hub.travel.RouteMath
import dev.caraalink.hub.travel.StopAdvice
import dev.caraalink.hub.travel.TravelMath
import dev.caraalink.hub.travel.TravelPlaces
import dev.caraalink.hub.travel.TravelPrefs
import dev.caraalink.hub.travel.TravelServices
import dev.caraalink.hub.travel.TravelSource
import dev.caraalink.hub.travel.TravelState
import dev.caraalink.hub.travel.TravelView
import dev.caraalink.hub.ui.LocalHubTicks
import dev.caraalink.hub.ui.theme.Hub
import dev.caraalink.hub.ui.theme.HubChip
import dev.caraalink.hub.ui.theme.HubDimens
import dev.caraalink.hub.ui.theme.HubGlass
import dev.caraalink.hub.ui.theme.HubIcon
import dev.caraalink.hub.ui.theme.HubIcons
import dev.caraalink.hub.ui.theme.HubPrimaryButton
import dev.caraalink.hub.ui.theme.HubThemes
import dev.caraalink.hub.ui.trips.BigValue
import dev.caraalink.hub.ui.trips.ScreenHeader
import dev.caraalink.hub.ui.welcome.DuaPlayer
import kotlinx.coroutines.delay

/** The travel source the car screens use: the live engine, or the test/preview override. */
@Composable
fun rememberTravelSource(): TravelSource {
    val ctx = LocalContext.current
    return remember { TravelServices.source(ctx) }
}

/**
 * "رحلة سفر" (FEATURES-v3 F14): time and km left, fuel and cost, cameras, the route with its stops,
 * the next fuel and rest stop, the weather along the road, and the dua / Maps / end buttons.
 * Without a trip it asks where to.
 */
@Composable
fun TravelScreen(nav: HubNavigator) {
    val source = rememberTravelSource()
    val state by source.state.collectAsState()
    var picking by rememberSaveable { mutableStateOf(false) }
    val view = (state as? TravelState.Active)?.view

    Column(Modifier.fillMaxSize().padding(HubDimens.ScreenPadding).testTag("hub_travel")) {
        ScreenHeader(
            stringResource(R.string.hub_title_travel),
            onBack = { if (picking && view != null) picking = false else nav.back() },
            subtitle = when {
                view == null || picking -> stringResource(R.string.hub_tr_where)
                else -> routeLine(view)
            },
        )
        if (view == null || picking) {
            DestinationPicker(Modifier.padding(top = 18.dp)) { place ->
                source.start(place)
                picking = false
            }
        } else {
            Dashboard(view, source, nav, onPick = { picking = true }, modifier = Modifier.padding(top = 18.dp))
        }
    }
}

@Composable
private fun routeLine(v: TravelView): String? {
    val to = v.destination?.name ?: return null
    return stringResource(R.string.hub_tr_route_line, v.originLabel ?: stringResource(R.string.hub_tr_here), to)
}

@Composable
private fun Dashboard(v: TravelView, source: TravelSource, nav: HubNavigator, onPick: () -> Unit, modifier: Modifier) {
    Column(modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(HubDimens.Gap)) {
        Row(Modifier.fillMaxWidth().weight(1f), horizontalArrangement = Arrangement.spacedBy(HubDimens.Gap)) {
            // RTL: numbers on the reading side, the map on the far side (mockup 01).
            SummaryCard(v, Modifier.width(452.dp).fillMaxHeight())
            HubGlass(Modifier.weight(1f).fillMaxHeight().testTag("travel_map")) {
                TravelMap(v, onPick, Modifier.fillMaxSize().clip(RoundedCornerShape(HubDimens.CardRadius)))
            }
        }
        Row(Modifier.fillMaxWidth().height(150.dp), horizontalArrangement = Arrangement.spacedBy(HubDimens.Gap)) {
            FuelCard(v, Modifier.weight(1f).fillMaxHeight())
            RestCard(v, Modifier.weight(1f).fillMaxHeight())
            WeatherCard(v, Modifier.weight(1f).fillMaxHeight())
        }
        Buttons(v, source, nav, onPick)
    }
}

@Composable
private fun SummaryCard(v: TravelView, modifier: Modifier) {
    val c = Hub.colors
    HubGlass(modifier.testTag("travel_summary")) {
        Column(Modifier.fillMaxSize().padding(horizontal = 26.dp, vertical = 22.dp)) {
            if (v.arrived) {
                Box(Modifier.fillMaxWidth().weight(1f), contentAlignment = Alignment.Center) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        HubChip(HubIcons.Flag, c.go, size = 84.dp)
                        Text(stringResource(R.string.hub_tr_arrived), style = Hub.type.title, color = c.textStrong,
                            modifier = Modifier.padding(top = 12.dp).testTag("travel_arrived"))
                    }
                }
                return@Column
            }
            Text(stringResource(R.string.hub_tr_left), style = Hub.type.label, color = c.label)
            Row(Modifier.fillMaxWidth().padding(top = 6.dp), verticalAlignment = Alignment.Bottom) {
                BigValue(v.remainingKm?.let { TravelFormat.km(it) } ?: "—", stringResource(R.string.hub_tr_km), size = 84,
                    modifier = Modifier.testTag("travel_km"))
                Spacer(Modifier.weight(1f))
                val min = v.remainingMin
                BigValue(
                    min?.let { TravelFormat.duration(it) } ?: v.navEta ?: "—",
                    if (min == null) null else if (min >= 60) stringResource(R.string.hub_tr_hours) else stringResource(R.string.hub_tr_minutes),
                    size = 64, modifier = Modifier.testTag("travel_time"),
                )
            }
            ProgressBar(v.progress, Modifier.padding(top = 18.dp))
            Spacer(Modifier.weight(1f))
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Stat(v.fuelLiters?.let { TravelFormat.whole(it) } ?: "—", stringResource(R.string.hub_tr_liters),
                    stringResource(R.string.hub_tr_fuel_needed), Modifier.weight(1f).testTag("travel_fuel_l"))
                StatDivider()
                Stat(v.costEgp?.let { TravelFormat.grouped(it) } ?: "—", stringResource(R.string.hub_tr_egp),
                    stringResource(R.string.hub_tr_cost), Modifier.weight(1f).testTag("travel_cost"))
                StatDivider()
                Stat(v.camerasAhead?.toString() ?: "—", null, stringResource(R.string.hub_tr_cameras), Modifier.weight(0.8f).testTag("travel_cams"))
            }
        }
    }
}

@Composable
private fun ProgressBar(progress: Float, modifier: Modifier) {
    val c = Hub.colors
    Box(modifier.fillMaxWidth().height(10.dp).clip(RoundedCornerShape(5.dp)).background(c.track)) {
        // Fills from the reading side (right in Arabic), like the trip moves along the line.
        Box(
            Modifier.fillMaxWidth(progress.coerceIn(0.02f, 1f)).fillMaxHeight().clip(RoundedCornerShape(5.dp))
                .background(Brush.horizontalGradient(listOf(c.accent2, c.accent1))),
        )
    }
}

@Composable
private fun Stat(value: String, unit: String?, label: String, modifier: Modifier) {
    Column(modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        BigValue(value, unit, size = 40)
        Text(label, style = Hub.type.caption, color = Hub.colors.label, maxLines = 1)
    }
}

@Composable
private fun StatDivider() = Box(Modifier.width(1.dp).height(56.dp).background(Hub.colors.cardBorder))

@Composable
private fun FuelCard(v: TravelView, modifier: Modifier) {
    val a = v.fuel
    val (title, line) = when {
        a != null -> {
            val km = TravelFormat.whole(a.distanceM / 1000)
            val name = a.stop.name ?: stringResource(R.string.hub_tr_station)
            val tail = a.tankPercentThere?.let { stringResource(R.string.hub_tr_tank_there, it.toString()) }
                ?: stringResource(R.string.hub_tr_in_min, a.minutes.toString())
            stringResource(if (a.due) R.string.hub_tr_fuel_due else R.string.hub_tr_fuel_in, km) to "$name · $tail"
        }
        v.mapsOnly -> stringResource(R.string.hub_tr_station) to stringResource(R.string.hub_tr_needs_dest)
        v.stopsState == LoadState.LOADING -> stringResource(R.string.hub_tr_station) to stringResource(R.string.hub_tr_fuel_loading)
        v.stopsState == LoadState.OFFLINE -> stringResource(R.string.hub_tr_station) to stringResource(R.string.hub_tr_offline_stops)
        (v.tankPercent ?: 100) < 30 -> stringResource(R.string.hub_tr_fuel_none_low) to ""
        else -> stringResource(R.string.hub_tr_fuel_none) to ""
    }
    StopCard(HubIcons.Fuel, HubThemes.TileFuel, title, line, hot = a?.due == true, tag = "travel_fuel", modifier = modifier)
}

@Composable
private fun RestCard(v: TravelView, modifier: Modifier) {
    val a: StopAdvice? = v.rest
    val (title, line) = when {
        a != null -> stringResource(if (a.due) R.string.hub_tr_rest_due else R.string.hub_tr_rest_in, a.minutes.toString()) to
            "${a.stop.name ?: stringResource(R.string.hub_tr_rest)} · ${stringResource(R.string.hub_tr_rest_line)}"
        v.mapsOnly -> stringResource(R.string.hub_tr_rest) to stringResource(R.string.hub_tr_needs_dest)
        v.stopsState == LoadState.LOADING -> stringResource(R.string.hub_tr_rest) to stringResource(R.string.hub_tr_fuel_loading)
        v.stopsState == LoadState.OFFLINE -> stringResource(R.string.hub_tr_rest) to stringResource(R.string.hub_tr_offline_stops)
        else -> stringResource(R.string.hub_tr_rest_none) to ""
    }
    StopCard(HubIcons.Timer, HubThemes.TilePrayer, title, line, hot = a?.due == true, tag = "travel_rest", modifier = modifier)
}

@Composable
private fun StopCard(
    icon: ImageVector, color: Color, title: String, line: String,
    hot: Boolean, tag: String, modifier: Modifier,
) {
    val c = Hub.colors
    HubGlass(modifier.testTag(tag), hot = if (hot) color else null) {
        Row(Modifier.fillMaxSize().padding(horizontal = 22.dp), verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            HubChip(icon, color, size = 64.dp)
            Column(Modifier.weight(1f)) {
                Text(title, style = Hub.type.heading, color = c.textStrong, maxLines = 1, overflow = TextOverflow.Ellipsis)
                if (line.isNotEmpty()) {
                    Text(line, style = Hub.type.caption, color = c.label, maxLines = 2, overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(top = 4.dp))
                }
            }
        }
    }
}

@Composable
private fun Buttons(v: TravelView, source: TravelSource, nav: HubNavigator, onPick: () -> Unit) {
    val ctx = LocalContext.current
    val ticks = LocalHubTicks.current
    val playing by DuaPlayer.playing.collectAsState()
    var confirmEnd by remember { mutableStateOf(false) }
    if (confirmEnd && ticks) LaunchedEffect(Unit) { delay(3_000); confirmEnd = false }
    Row(Modifier.fillMaxWidth().height(72.dp), horizontalArrangement = Arrangement.spacedBy(HubDimens.Gap)) {
        HubPrimaryButton(
            onClick = {
                if (playing) DuaPlayer.stop()
                else {
                    val w = Ws2Prefs.read(PreferenceManager.getDefaultSharedPreferences(ctx))
                    DuaPlayer.playOncePerDrive(ctx, w.duaFile, w.duaTrimStartMs, w.duaTrimEndMs, bundled = w.duaBundled,
                        lineStartsMs = w.lineStartsMs, force = true)
                }
            },
            color = HubThemes.TilePrayer, modifier = Modifier.weight(1f).fillMaxHeight().testTag("travel_dua"),
        ) {
            ButtonText(stringResource(R.string.hub_tr_dua), if (playing) HubIcons.Stop else HubIcons.Triangle)
        }
        // Started by Maps without a destination: the middle button picks one instead (Maps is already navigating).
        val dest = v.destination
        HubPrimaryButton(
            onClick = { if (dest == null) onPick() else if (TravelServices.openInMaps(ctx, dest)) nav.openAndroidAuto() },
            color = HubThemes.TileTrips, modifier = Modifier.weight(1f).fillMaxHeight().testTag("travel_maps"),
        ) { ButtonText(stringResource(if (dest == null) R.string.hub_tr_pick else R.string.hub_tr_open_maps), HubIcons.Pin) }
        HubPrimaryButton(
            onClick = { if (confirmEnd) { source.end(); nav.back() } else confirmEnd = true },
            color = if (confirmEnd) Hub.colors.hot else Color(0xFF4B5563),
            modifier = Modifier.weight(1f).fillMaxHeight().testTag("travel_end"),
        ) {
            ButtonText(stringResource(if (confirmEnd) R.string.hub_tr_end_confirm else R.string.hub_tr_end), HubIcons.Flag)
        }
    }
}

@Composable
private fun ButtonText(text: String, icon: ImageVector) {
    HubIcon(icon, tint = Color.White, size = 24.dp)
    Text("  $text", style = Hub.type.body, color = Color.White, maxLines = 1)
}

/** Picks a destination: recent ones first, then Egypt's usual road-trip ends, with the rough distance from here. */
@Composable
internal fun DestinationPicker(modifier: Modifier = Modifier, onPick: (Place) -> Unit) {
    val ctx = LocalContext.current
    val recent = remember { TravelPrefs(PreferenceManager.getDefaultSharedPreferences(ctx)).recent() }
    val drive by HubServices.drive.state.collectAsState()
    val here = drive.lat?.let { lat -> drive.lon?.let { lon -> GeoPoint(lat, lon) } }
    // Places right where the car is are not trips: left out (needs a fix; otherwise all are shown).
    val places = remember(recent, here == null) {
        TravelPlaces.forPicker(recent, max = 24).filter { p -> here == null || RouteMath.distanceM(here, p.point) > NEAR_M }.take(16)
    }
    val recentNames = remember(recent) { recent.map { it.name }.toSet() }
    Column(modifier.fillMaxSize().testTag("travel_picker"), verticalArrangement = Arrangement.spacedBy(HubDimens.Gap)) {
        places.chunked(PICKER_COLUMNS).forEach { row ->
            Row(Modifier.fillMaxWidth().weight(1f), horizontalArrangement = Arrangement.spacedBy(HubDimens.Gap)) {
                row.forEach { p ->
                    PlaceTile(p, here, p.name in recentNames, Modifier.weight(1f).fillMaxHeight()) { onPick(p) }
                }
                repeat(PICKER_COLUMNS - row.size) { Spacer(Modifier.weight(1f)) }
            }
        }
        Text(stringResource(R.string.hub_tr_pick_hint), style = Hub.type.caption, color = Hub.colors.label)
    }
}

private const val PICKER_COLUMNS = 4
private const val NEAR_M = 15_000.0

@Composable
private fun PlaceTile(p: Place, here: GeoPoint?, recent: Boolean, modifier: Modifier, onClick: () -> Unit) {
    val c = Hub.colors
    HubGlass(modifier.testTag("travel_place_${p.name}"), onClick = onClick, radius = HubDimens.CardRadiusSmall) {
        Row(Modifier.fillMaxSize().padding(horizontal = 18.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(p.name, style = Hub.type.body, color = c.textStrong, maxLines = 1, overflow = TextOverflow.Ellipsis)
                if (here != null) {
                    val km = RouteMath.distanceM(here, p.point) * TravelMath.STRAIGHT_DETOUR / 1000
                    Text(stringResource(R.string.hub_tr_about_km, TravelFormat.roundKm(km)), style = Hub.type.caption, color = c.label)
                }
            }
            if (recent) HubIcon(HubIcons.Timer, tint = c.accent2, size = 22.dp)
        }
    }
}
