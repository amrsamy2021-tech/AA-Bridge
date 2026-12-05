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
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.shape.RoundedCornerShape
import dev.caraalink.R
import dev.caraalink.hub.core.DriveState
import dev.caraalink.hub.core.HubNavigator
import dev.caraalink.hub.core.HubServices
import dev.caraalink.hub.core.Trip
import dev.caraalink.hub.ui.LocalHubClock
import dev.caraalink.hub.ui.theme.Hub
import dev.caraalink.hub.ui.theme.HubChip
import dev.caraalink.hub.ui.theme.HubDimens
import dev.caraalink.hub.ui.theme.HubGlass
import dev.caraalink.hub.ui.theme.HubIcons
import dev.caraalink.hub.ui.theme.localDigits
import java.time.LocalDate

/** Slate chip colour for past trips (prototype). */
private val PastTrip = Color(0xFF64748B)

/** "رحلاتي": drives newest first (the one in progress on top), the selected drive's route on the side. */
@Composable
fun TripsScreen(nav: HubNavigator) {
    val trips by HubServices.trips.trips.collectAsState(initial = emptyList())
    val drive by HubServices.drive.state.collectAsState()
    val clock = LocalHubClock.current
    val sorted = remember(trips) { trips.sortedByDescending { it.startMs } }
    var selectedId by rememberSaveable { mutableStateOf<Long?>(null) }
    val selected = sorted.firstOrNull { it.id == selectedId } ?: sorted.firstOrNull()
    val monthKm = remember(trips) {
        val since = clock.millis() - 30L * 86_400_000L
        trips.filter { it.startMs >= since }.sumOf { it.km.toDouble() }.toFloat()
    }

    Column(Modifier.fillMaxSize().padding(HubDimens.ScreenPadding).testTag("hub_trips")) {
        ScreenHeader(
            stringResource(R.string.hub_title_trips), onBack = { nav.back() },
            subtitle = stringResource(R.string.hub_trips_subtitle, km(monthKm)),
        )
        Row(Modifier.fillMaxSize().padding(top = 18.dp), horizontalArrangement = Arrangement.spacedBy(HubDimens.Gap)) {
            // RTL: the map takes the reading side, the list the far side (prototype).
            Box(
                Modifier.weight(1f).fillMaxHeight().clip(RoundedCornerShape(HubDimens.CardRadius)).testTag("trip_route"),
            ) { RouteMap(selected) }
            LazyColumn(
                Modifier.weight(1f).fillMaxHeight().testTag("trips_list"),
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
        }
    }
}

@Composable
private fun CurrentTripRow(drive: DriveState) {
    val green = Hub.colors.accent1
    HubGlass(Modifier.fillMaxWidth().height(96.dp).testTag("trip_current"), hot = green, radius = HubDimens.CardRadiusSmall) {
        TripRowContent(
            chip = { HubChip(HubIcons.Gauge, green, size = 46.dp) },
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
        TripRowContent({ HubChip(HubIcons.Route, PastTrip, size = 46.dp) }, title, line, km(t.km))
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

/** Dark street map with the route glowing from blue (start) to green (end); label pill in the corner. */
@Composable
private fun RouteMap(trip: Trip?) {
    val c = Hub.colors
    val points = remember(trip?.polyline) { trip?.let { Polyline.decode(it.polyline) }.orEmpty() }
    Box(Modifier.fillMaxSize()) {
        Canvas(Modifier.fillMaxSize()) {
            darkStreets()
            if (points.size >= 2) glowRoute(Polyline.project(points, size.width, size.height, pad = 90f), c.accent2, c.accent1)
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
