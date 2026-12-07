package dev.caraalink.hub.ui.trips

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.ui.unit.sp
import dev.caraalink.hub.ui.theme.tightLine
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.res.imageResource
import dev.caraalink.hub.ui.theme.clayRes
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.shape.RoundedCornerShape
import dev.caraalink.R
import dev.caraalink.hub.core.DriveState
import dev.caraalink.hub.core.HubNavigator
import dev.caraalink.hub.core.HubScreen
import dev.caraalink.hub.core.HubServices
import dev.caraalink.hub.core.Trip
import dev.caraalink.hub.ui.LocalHubClock
import dev.caraalink.hub.ui.theme.Hub
import dev.caraalink.hub.ui.theme.HubDimens
import dev.caraalink.hub.ui.theme.HubGlass
import dev.caraalink.hub.ui.theme.HubIcon
import dev.caraalink.hub.ui.theme.HubIcons
import dev.caraalink.hub.ui.theme.HubPrimaryButton
import dev.caraalink.hub.ui.theme.HubThemes
import dev.caraalink.hub.ui.theme.localDigits
import java.time.LocalDate

/** Tile behind the clay route art of past trips (PLAN §8 row 17: ink at 5 %, #ffffff0d on the dark look). */
private const val PAST_TILE_ALPHA = 0x0D / 255f


/** "رحلاتي": drives newest first (the one in progress on top), the selected drive's route on the side. */
@Composable
fun TripsScreen(nav: HubNavigator) {
    val trips by HubServices.trips.trips.collectAsState(initial = emptyList())
    val drive by HubServices.drive.state.collectAsState()
    val clock = LocalHubClock.current
    val sorted = remember(trips) { trips.sortedByDescending { it.startMs } }
    var selectedId by rememberSaveable { mutableStateOf<Long?>(null) }
    val selected = sorted.firstOrNull { it.id == selectedId } ?: sorted.firstOrNull()
    val month = remember(trips) { MonthStats.of(trips, clock.millis()) }
    val monthKm = month.km

    Column(Modifier.fillMaxSize().padding(HubDimens.ScreenPadding).testTag("hub_trips")) {
        ScreenHeader(
            stringResource(R.string.hub_title_trips), onBack = { nav.back() },
            subtitle = stringResource(R.string.hub_trips_subtitle, km(monthKm)),
        ) {
            // Road trip (FEATURES-v3 F14): plan a long drive from here.
            HubPrimaryButton(onClick = { nav.go(HubScreen.TRAVEL) }, color = HubThemes.TileTrips,
                modifier = Modifier.height(64.dp).testTag("trips_travel")) {
                HubIcon(HubIcons.Route, tint = Color.White, size = 24.dp)
                Text("  " + stringResource(R.string.hub_tr_start_button), style = Hub.type.body, color = Color.White)
            }
        }
        Row(Modifier.fillMaxSize().padding(top = 18.dp), horizontalArrangement = Arrangement.spacedBy(HubDimens.Gap)) {
            // RTL: the map takes the reading side, the list the far side (prototype).
            Box(
                Modifier.weight(1f).fillMaxHeight().clip(RoundedCornerShape(HubDimens.CardRadius)).testTag("trip_route"),
            ) { RouteMap(selected) }
            Column(Modifier.weight(1f).fillMaxHeight(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            LazyColumn(
                Modifier.weight(1f).fillMaxWidth().testTag("trips_list"),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                if (drive.moving) item { CurrentTripRow(drive) }
                if (sorted.isEmpty() && !drive.moving) item {
                    HubGlass(Modifier.fillMaxWidth()) {
                        Text(stringResource(R.string.hub_trips_empty), style = Hub.type.body, color = Hub.colors.label,
                            modifier = Modifier.padding(24.dp))
                    }
                }
                items(sorted, key = { it.id }) { t ->
                    TripRow(t, selected = t.id == selected?.id) { selectedId = t.id }
                }
            }
            MonthSummary(month)
            }
        }
    }
}

@Composable
private fun CurrentTripRow(drive: DriveState) {
    val green = Hub.colors.accent1
    HubGlass(Modifier.fillMaxWidth().height(96.dp).testTag("trip_current"), hot = green, radius = HubDimens.CardRadiusSmall) {
        TripRowContent(
            chip = { ClayTile("gauge", HubIcons.Gauge, green.copy(alpha = 0.16f)) },
            title = stringResource(R.string.hub_trip_current),
            line = stringResource(R.string.hub_trip_now_line, duration(drive.tripMinutes.toLong()), whole(drive.tripMaxKmh)),
            km = km(drive.tripKm),
        )
    }
}

@Composable
private fun TripRow(t: Trip, selected: Boolean, onClick: () -> Unit) {
    val zone = LocalHubClock.current.zone
    val today = LocalDate.now(LocalHubClock.current)
    val title = if (t.startLabel != null && t.endLabel != null) stringResource(R.string.hub_trip_route, t.startLabel, t.endLabel)
    else t.endLabel ?: t.startLabel ?: stringResource(R.string.hub_trip_untitled)
    val minutes = (t.endMs - t.startMs) / 60_000
    val whenText = dayLabel(t.startMs, today, zone, withTime = t.startMs > today.atStartOfDay(zone).toInstant().toEpochMilli())
    val line = listOfNotNull(whenText, duration(minutes), t.costEgp?.let { stringResource(R.string.hub_egp_value, whole(it)) })
        .joinToString(" • ")
    HubGlass(
        Modifier.fillMaxWidth().height(96.dp).testTag("trip_${t.id}"), onClick = onClick,
        hot = if (selected) Hub.colors.accent2.copy(alpha = 0.35f) else null, radius = HubDimens.CardRadiusSmall,
    ) {
        TripRowContent({ ClayTile("trips", HubIcons.Route, Hub.colors.ink.copy(alpha = PAST_TILE_ALPHA)) }, title, line, km(t.km))
    }
}

/** Chip, then title over its detail line, then the distance in big Light numerals at the far end. */
@Composable
private fun TripRowContent(chip: @Composable () -> Unit, title: String, line: String, km: String) {
    Row(Modifier.fillMaxSize().padding(horizontal = 20.dp), verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(16.dp)) {
        chip()
        Column(Modifier.weight(1f)) {
            Text(localDigits(title), style = Hub.type.heading, color = Hub.colors.textStrong, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(localDigits(line), style = Hub.type.caption, color = Hub.colors.label, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        BigValue(km, stringResource(R.string.hub_km_unit), size = 34)
    }
}

/** Street map with the route glowing from blue (start) to green (end); label pill in the corner. */
@Composable
private fun RouteMap(trip: Trip?) {
    val c = Hub.colors
    val points = remember(trip?.polyline) { trip?.let { Polyline.decode(it.polyline) }.orEmpty() }
    Box(Modifier.fillMaxSize()) {
        val ctx = LocalContext.current
        val homeArt = remember { clayRes(ctx, "home") }.takeIf { it != 0 }?.let { ImageBitmap.imageResource(it) }
        val pinArt = remember { clayRes(ctx, "pin") }.takeIf { it != 0 }?.let { ImageBitmap.imageResource(it) }
        Canvas(Modifier.fillMaxSize()) {
            streetMap(c.map)
            if (points.size >= 2) {
                val xy = Polyline.project(points, size.width, size.height, pad = 90f)
                glowRoute(xy, c.accent2, c.accent1, hole = c.map.base)
                // Clay markers standing on the route ends (PLAN §8 row 17): home at the start, pin at the end.
                val m = 56.dp.toPx()
                homeArt?.let { marker(it, xy.first(), m) }
                pinArt?.let { marker(it, xy.last(), m) }
            }
        }
        val label = when {
            trip == null -> null
            points.size < 2 -> stringResource(R.string.hub_trip_no_route)
            trip.startLabel != null && trip.endLabel != null ->
                stringResource(R.string.hub_trip_route, trip.startLabel, trip.endLabel) + " • " + stringResource(R.string.hub_km_value, km(trip.km))
            else -> stringResource(R.string.hub_km_value, km(trip.km))
        }
        if (label != null) {
            HubGlass(Modifier.align(Alignment.BottomStart).padding(16.dp), radius = 50.dp) {
                Text(localDigits(label), style = Hub.type.caption, color = c.text,
                    modifier = Modifier.padding(horizontal = 18.dp, vertical = 10.dp))
            }
        }
    }
}

/** Draws [art] standing on [at] (its bottom centre a little below the point), [px] square. */
private fun androidx.compose.ui.graphics.drawscope.DrawScope.marker(art: ImageBitmap, at: Pair<Float, Float>, px: Float) {
    val left = (at.first - px / 2).toInt()
    val top = (at.second - px * 0.92f).toInt()
    drawImage(
        art, dstOffset = androidx.compose.ui.unit.IntOffset(left, top),
        dstSize = androidx.compose.ui.unit.IntSize(px.toInt(), px.toInt()),
        filterQuality = androidx.compose.ui.graphics.FilterQuality.High,
    )
}

/** The last 30 days of drives, for the summary card (PLAN §8 row 17). */
data class MonthStats(val count: Int, val hours: Float, val fuelEgp: Float, val avgKmh: Float, val km: Float) {
    companion object {
        fun of(trips: List<Trip>, nowMs: Long): MonthStats {
            val recent = trips.filter { it.startMs >= nowMs - 30L * 86_400_000L }
            val km = recent.sumOf { it.km.toDouble() }.toFloat()
            val hours = recent.sumOf { (it.endMs - it.startMs).coerceAtLeast(0L) }.toFloat() / 3_600_000f
            val fuel = recent.sumOf { (it.costEgp ?: 0f).toDouble() }.toFloat()
            return MonthStats(recent.size, hours, fuel, if (hours > 0f) km / hours else 0f, km)
        }
    }
}

/** Four columns: clay icon 36 dp, Cairo numeral 22 sp, 12 sp label. */
@Composable
private fun MonthSummary(m: MonthStats) {
    HubGlass(Modifier.fillMaxWidth().height(112.dp).testTag("trips_summary"), radius = HubDimens.CardRadiusSmall) {
        Row(Modifier.fillMaxSize().padding(horizontal = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            SummaryCell("flag", HubIcons.Flag, whole(m.count.toFloat()), stringResource(R.string.hub_trips_sum_count))
            SummaryCell("timer", HubIcons.Timer, stringResource(R.string.hub_trips_sum_hours_value, whole(m.hours)), stringResource(R.string.hub_trips_sum_hours))
            SummaryCell("fuel", HubIcons.Fuel, stringResource(R.string.hub_egp_value, whole(m.fuelEgp)), stringResource(R.string.hub_trips_sum_fuel))
            SummaryCell("gauge", HubIcons.Gauge, whole(m.avgKmh), stringResource(R.string.hub_trips_sum_avg))
        }
    }
}

@Composable
private fun androidx.compose.foundation.layout.RowScope.SummaryCell(art: String, fallback: androidx.compose.ui.graphics.vector.ImageVector, value: String, label: String) {
    val ctx = LocalContext.current
    val res = remember(art) { clayRes(ctx, art) }
    Column(Modifier.weight(1f).testTag("trips_sum_$art"), horizontalAlignment = Alignment.CenterHorizontally) {
        if (res != 0) androidx.compose.foundation.Image(androidx.compose.ui.res.painterResource(res), null, Modifier.size(36.dp))
        else dev.caraalink.hub.ui.theme.HubIcon(fallback, size = 24.dp, modifier = Modifier.padding(6.dp))
        Text(
            localDigits(value), style = Hub.type.number.copy(fontSize = 22.sp, lineHeight = 24.sp), color = Hub.colors.textStrong,
            maxLines = 1, modifier = Modifier.tightLine(26.dp),
        )
        Text(label, style = Hub.type.caption.copy(fontSize = 12.sp), color = Hub.colors.label, maxLines = 1)
    }
}
