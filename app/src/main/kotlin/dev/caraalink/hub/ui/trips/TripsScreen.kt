package dev.caraalink.hub.ui.trips

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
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
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import dev.caraalink.R
import dev.caraalink.hub.core.DriveState
import dev.caraalink.hub.core.HubNavigator
import dev.caraalink.hub.core.HubServices
import dev.caraalink.hub.core.Trip
import dev.caraalink.hub.ui.LocalHubClock
import dev.caraalink.hub.ui.theme.BackButton
import dev.caraalink.hub.ui.theme.Hub
import dev.caraalink.hub.ui.theme.HubCard
import dev.caraalink.hub.ui.theme.HubDimens
import dev.caraalink.hub.ui.theme.localDigits
import java.time.LocalDate

/** "رحلاتي": drives newest first (the one in progress on top), the selected drive's route on the side. */
@Composable
fun TripsScreen(nav: HubNavigator) {
    val trips by HubServices.trips.trips.collectAsState(initial = emptyList())
    val drive by HubServices.drive.state.collectAsState()
    val sorted = remember(trips) { trips.sortedByDescending { it.startMs } }
    var selectedId by rememberSaveable { mutableStateOf<Long?>(null) }
    val selected = sorted.firstOrNull { it.id == selectedId } ?: sorted.firstOrNull()

    Column(Modifier.fillMaxSize().padding(HubDimens.ScreenPadding).testTag("hub_trips")) {
        ScreenHeader(stringResource(R.string.hub_title_trips), onBack = { nav.back() })
        Row(Modifier.fillMaxSize().padding(top = 14.dp), horizontalArrangement = Arrangement.spacedBy(HubDimens.Gap)) {
            LazyColumn(
                Modifier.weight(1f).fillMaxHeight().testTag("trips_list"),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                if (drive.moving) item { CurrentTripRow(drive) }
                if (sorted.isEmpty() && !drive.moving) item {
                    HubCard(Modifier.fillMaxWidth()) {
                        Text(stringResource(R.string.hub_trips_empty), style = Hub.type.body, color = Hub.colors.muted,
                            modifier = Modifier.padding(24.dp))
                    }
                }
                itemsIndexed(sorted, key = { _, t -> t.id }) { _, t ->
                    TripRow(t, selected = t.id == selected?.id) { selectedId = t.id }
                }
            }
            HubCard(Modifier.weight(1f).fillMaxHeight().testTag("trip_route")) {
                RouteMap(selected)
            }
        }
    }
}

/** Back card then the title, on the reading side (right in Arabic). */
@Composable
fun ScreenHeader(title: String, onBack: () -> Unit, trailing: @Composable () -> Unit = {}) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(18.dp)) {
        BackButton(onBack)
        Text(title, style = Hub.type.title, color = Hub.colors.textStrong, modifier = Modifier.weight(1f))
        trailing()
    }
}

@Composable
private fun CurrentTripRow(drive: DriveState) {
    val c = Hub.colors
    HubCard(Modifier.fillMaxWidth().heightIn(min = HubDimens.MinTouch).testTag("trip_current"),
        background = c.accent1.copy(alpha = 0.12f), borderColor = c.accent1.copy(alpha = 0.4f)) {
        Column(Modifier.padding(horizontal = 22.dp, vertical = 14.dp)) {
            Text(stringResource(R.string.hub_trip_current), style = Hub.type.heading, color = c.accent1)
            Text(
                stringResource(R.string.hub_km_value, km(drive.tripKm)) + " • " + duration(drive.tripMinutes.toLong()) +
                    " • " + stringResource(R.string.hub_trip_max, stringResource(R.string.hub_kmh_value, whole(drive.tripMaxKmh))),
                style = Hub.type.label, color = c.subtle,
            )
        }
    }
}

@Composable
private fun TripRow(t: Trip, selected: Boolean, onClick: () -> Unit) {
    val c = Hub.colors
    val zone = LocalHubClock.current.zone
    val today = LocalDate.now(LocalHubClock.current)
    val title = if (t.startLabel != null && t.endLabel != null) stringResource(R.string.hub_trip_route, t.startLabel, t.endLabel)
    else t.endLabel ?: t.startLabel ?: stringResource(R.string.hub_trip_untitled)
    val minutes = (t.endMs - t.startMs) / 60_000
    val avg = stringResource(R.string.hub_kmh_value, whole(t.avgKmh))
    val line = if (t.costEgp != null) stringResource(R.string.hub_trip_line_cost, km(t.km), duration(minutes), avg, whole(t.costEgp))
    else stringResource(R.string.hub_trip_line, km(t.km), duration(minutes), avg)
    HubCard(
        Modifier.fillMaxWidth().heightIn(min = 96.dp).testTag("trip_${t.id}"), onClick = onClick,
        borderColor = if (selected) c.accent2.copy(alpha = 0.55f) else null,
    ) {
        Row(Modifier.padding(horizontal = 22.dp, vertical = 14.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(title, style = Hub.type.heading, color = c.textStrong, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(line, style = Hub.type.label, color = c.subtle, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            Text(dayLabel(t.startMs, today, zone, withTime = t.startMs > today.atStartOfDay(zone).toInstant().toEpochMilli()),
                style = Hub.type.label, color = c.muted)
        }
    }
}

/** A dark street grid with the route drawn on it: start dot in accent two, end dot red. */
@Composable
private fun RouteMap(trip: Trip?) {
    val c = Hub.colors
    val points = remember(trip?.polyline) { trip?.let { Polyline.decode(it.polyline) }.orEmpty() }
    Box(Modifier.fillMaxSize()) {
        Canvas(Modifier.fillMaxSize()) {
            val grid = c.textStrong.copy(alpha = 0.05f)
            val step = size.width / 4
            for (i in 1..3) {
                drawLine(grid, Offset(step * i + (i - 2) * 12f, 0f), Offset(step * i - (i - 2) * 8f, size.height), 14f)
            }
            val vStep = size.height / 3
            for (i in 1..2) drawLine(grid, Offset(0f, vStep * i + 18f * (i - 1)), Offset(size.width, vStep * i - 20f), 14f)
            if (points.size >= 2) {
                val xy = Polyline.project(points, size.width, size.height, pad = 60f)
                val path = Path().apply {
                    moveTo(xy[0].first, xy[0].second)
                    for (k in 1 until xy.size) lineTo(xy[k].first, xy[k].second)
                }
                drawPath(path, c.accent1, style = Stroke(12f, cap = StrokeCap.Round, join = StrokeJoin.Round))
                drawCircle(c.accent2, 16f, Offset(xy.first().first, xy.first().second))
                drawCircle(c.hot, 16f, Offset(xy.last().first, xy.last().second))
            }
        }
        val label = when {
            trip == null -> null
            points.size < 2 -> stringResource(R.string.hub_trip_no_route)
            trip.startLabel != null && trip.endLabel != null -> stringResource(R.string.hub_trip_route, trip.startLabel, trip.endLabel)
            else -> null
        }
        if (label != null) {
            Text(
                localDigits(label), style = Hub.type.label, color = c.text,
                modifier = Modifier.align(Alignment.BottomEnd).padding(18.dp).clip(RoundedCornerShape(30.dp))
                    .background(c.background.copy(alpha = 0.8f)).padding(horizontal = 18.dp, vertical = 8.dp),
            )
        }
    }
}
