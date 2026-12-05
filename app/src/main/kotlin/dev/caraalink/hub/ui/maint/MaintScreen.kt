package dev.caraalink.hub.ui.maint

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import dev.caraalink.R
import dev.caraalink.hub.core.HubNavigator
import dev.caraalink.hub.core.HubServices
import dev.caraalink.hub.core.MaintItem
import dev.caraalink.hub.ui.LocalHubClock
import dev.caraalink.hub.ui.fuel.FuelStats
import dev.caraalink.hub.ui.theme.Hub
import dev.caraalink.hub.ui.theme.HubCard
import dev.caraalink.hub.ui.theme.HubColors
import dev.caraalink.hub.ui.theme.HubDimens
import dev.caraalink.hub.ui.theme.localDigits
import dev.caraalink.hub.ui.trips.ScreenHeader
import kotlinx.coroutines.launch
import kotlin.math.abs

/** Service reminders: one bar per item, coloured by how due it is, and "اتعمل" to reset it. */
@Composable
fun MaintScreen(nav: HubNavigator) {
    val items by HubServices.maint.items.collectAsState(initial = emptyList())
    val fills by HubServices.fuel.fills.collectAsState(initial = emptyList())
    val odometer = FuelStats.odometerKm(fills)
    val now = LocalHubClock.current.millis()
    val scope = rememberCoroutineScope()
    val sorted = items.map { it to MaintStatus.of(it, odometer, now) }.sortedByDescending { it.second.used }

    Column(Modifier.fillMaxSize().padding(HubDimens.ScreenPadding).testTag("hub_maint")) {
        ScreenHeader(stringResource(R.string.hub_title_maint), onBack = { nav.back() }) {
            if (odometer != null) Text(
                stringResource(R.string.hub_maint_odometer, localDigits(Math.round(odometer).toString())),
                style = Hub.type.body, color = Hub.colors.muted,
            )
        }
        LazyColumn(Modifier.fillMaxSize().padding(top = 14.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            items(sorted, key = { it.first.id }) { (item, status) ->
                MaintRow(item, status) { scope.launch { HubServices.maint.markDone(item.id, odometer) } }
            }
        }
    }
}

fun HubColors.forLevel(level: MaintStatus.Level): Color = when (level) {
    MaintStatus.Level.OK -> accent1
    MaintStatus.Level.WARN -> warn
    MaintStatus.Level.DUE -> hot
    MaintStatus.Level.UNKNOWN -> muted
}

@Composable
private fun MaintRow(item: MaintItem, status: MaintStatus, onDone: () -> Unit) {
    val c = Hub.colors
    val color = c.forLevel(status.level)
    HubCard(Modifier.fillMaxWidth().heightIn(min = 110.dp).testTag("maint_${item.id}")) {
        Row(Modifier.padding(horizontal = 24.dp, vertical = 16.dp), verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(22.dp)) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(item.name, style = Hub.type.heading, color = c.textStrong, modifier = Modifier.weight(1f),
                        maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(statusText(status), style = Hub.type.body, color = color, modifier = Modifier.testTag("maint_status_${item.id}"))
                }
                Canvas(Modifier.fillMaxWidth().height(14.dp)) {
                    drawRoundRect(c.track, cornerRadius = CornerRadius(7f * density, 7f * density))
                    // Bars fill from the reading side: right in Arabic.
                    val w = size.width * status.used.coerceIn(0f, 1f)
                    val rtl = layoutDirection == androidx.compose.ui.unit.LayoutDirection.Rtl
                    if (w > 0f) drawRoundRect(color, topLeft = androidx.compose.ui.geometry.Offset(if (rtl) size.width - w else 0f, 0f),
                        size = Size(w, size.height), cornerRadius = CornerRadius(7f * density, 7f * density))
                }
            }
            HubCard(Modifier.size(width = 150.dp, height = HubDimens.MinTouch).testTag("maint_done_${item.id}"), onClick = onDone,
                contentAlignment = Alignment.Center, borderColor = color.copy(alpha = 0.5f)) {
                Text("✓ " + stringResource(R.string.hub_maint_done), style = Hub.type.body, color = c.textStrong)
            }
        }
    }
}

@Composable
private fun statusText(s: MaintStatus): String {
    // Show whichever limit is closer; km first when both are close.
    val kmCloser = s.kmLeft != null && (s.daysLeft == null || s.kmLeft < 2_000 || s.kmLeft / 50 < s.daysLeft)
    return when {
        s.level == MaintStatus.Level.UNKNOWN -> stringResource(R.string.hub_maint_unknown)
        kmCloser && s.kmLeft!! > 0 -> stringResource(R.string.hub_maint_km_left, localDigits(s.kmLeft.toString()))
        kmCloser -> stringResource(R.string.hub_maint_km_over, localDigits(abs(s.kmLeft!!).toString()))
        s.daysLeft!! > 0 -> stringResource(R.string.hub_maint_days_left, localDigits(s.daysLeft.toString()))
        else -> stringResource(R.string.hub_maint_days_over, localDigits(abs(s.daysLeft).toString()))
    }
}
