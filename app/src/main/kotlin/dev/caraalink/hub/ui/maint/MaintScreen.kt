package dev.caraalink.hub.ui.maint

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import dev.caraalink.R
import dev.caraalink.hub.core.HubNavigator
import dev.caraalink.hub.core.HubServices
import dev.caraalink.hub.core.MaintItem
import dev.caraalink.hub.ui.LocalHubClock
import dev.caraalink.hub.ui.fuel.Refuel
import dev.caraalink.hub.ui.theme.Hub
import dev.caraalink.hub.ui.trips.ClayTile
import dev.caraalink.hub.ui.theme.HubColors
import dev.caraalink.hub.ui.theme.HubDimens
import dev.caraalink.hub.ui.theme.HubGlass
import dev.caraalink.hub.ui.theme.HubIcons
import dev.caraalink.hub.ui.theme.localDigits
import dev.caraalink.hub.ui.trips.BigValue
import dev.caraalink.hub.ui.trips.ScreenHeader
import dev.caraalink.hub.ui.trips.grouped
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.roundToInt

/** Status colours from the prototype: fine, soon, now. */
object MaintColors {
    val Ok = Color(0xFF22C55E)
    val Warn = Color(0xFFF59E0B)
    val Due = Color(0xFFF43F5E)
}

/** Service reminders: a glass card per item with its progress bar, coloured by how due it is, and "اتعمل" to reset it. */
@Composable
fun MaintScreen(nav: HubNavigator) {
    val loaded by HubServices.maint.items.collectAsState(initial = null)
    val items = loaded.orEmpty()
    val fills by HubServices.fuel.fills.collectAsState(initial = emptyList())
    val trips by HubServices.trips.trips.collectAsState(initial = emptyList())
    val odometer = Refuel.odometerKm(fills, trips)
    val now = LocalHubClock.current.millis()
    val scope = rememberCoroutineScope()
    val sorted = items.map { it to MaintStatus.of(it, odometer, now) }.sortedByDescending { it.second.used }
    // A fresh install has no items: add the four standard ones once, not set up yet (on-device test 2026-12-06).
    val defaults = MaintDefaults.items(
        stringResource(R.string.hub_maint_def_oil), stringResource(R.string.hub_maint_def_filter),
        stringResource(R.string.hub_maint_def_licence), stringResource(R.string.hub_maint_def_insurance),
    )
    LaunchedEffect(loaded?.isEmpty()) {
        if (loaded?.isEmpty() == true) defaults.forEach { HubServices.maint.upsert(it) }
    }
    val anyUnset = sorted.any { it.second.level == MaintStatus.Level.UNKNOWN }

    Column(Modifier.fillMaxSize().padding(HubDimens.ScreenPadding).testTag("hub_maint")) {
        ScreenHeader(
            stringResource(R.string.hub_title_maint), onBack = { nav.back() },
            subtitle = listOfNotNull(
                odometer?.let { stringResource(R.string.hub_maint_odometer, grouped(it)) },
                if (anyUnset) stringResource(R.string.hub_maint_setup_hint) else null,
            ).joinToString(" • ").ifEmpty { null },
        )
        LazyVerticalGrid(
            GridCells.Fixed(2), Modifier.fillMaxSize().padding(top = 18.dp),
            horizontalArrangement = Arrangement.spacedBy(HubDimens.Gap), verticalArrangement = Arrangement.spacedBy(HubDimens.Gap),
        ) {
            items(sorted, key = { it.first.id }) { (item, status) ->
                MaintCard(item, status) { scope.launch { HubServices.maint.markDone(item.id, odometer) } }
            }
        }
    }
}

/** Red when due or under a tenth of the interval left, amber when the status says warn, else green. */
fun MaintStatus.color(): Color = when {
    level == MaintStatus.Level.DUE || (level == MaintStatus.Level.WARN && used >= 0.9f) -> MaintColors.Due
    level == MaintStatus.Level.WARN -> MaintColors.Warn
    level == MaintStatus.Level.OK -> MaintColors.Ok
    else -> Color(0xFF64748B)
}

/** Kept for other screens that colour by level with the theme. */
fun HubColors.forLevel(level: MaintStatus.Level): Color = when (level) {
    MaintStatus.Level.OK -> accent1
    MaintStatus.Level.WARN -> warn
    MaintStatus.Level.DUE -> hot
    MaintStatus.Level.UNKNOWN -> muted
}

@Composable
private fun MaintCard(item: MaintItem, status: MaintStatus, onDone: () -> Unit) {
    val c = Hub.colors
    val color = status.color()
    HubGlass(Modifier.fillMaxWidth().height(270.dp).testTag("maint_${item.id}")) {
        Column(Modifier.fillMaxSize().padding(horizontal = 26.dp, vertical = 24.dp)) {
            Row(Modifier.weight(1f), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                val (art, line) = maintArt(item)
                ClayTile(art, line, color.copy(alpha = 0.13f), size = 64.dp, radius = 18.dp)
                Column(Modifier.weight(1f)) {
                    Text(item.name, style = Hub.type.heading, color = c.textStrong, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(statusText(status), style = Hub.type.body, color = color, modifier = Modifier.testTag("maint_status_${item.id}"))
                }
                if (status.level != MaintStatus.Level.UNKNOWN) {
                    BigValue(localDigits("٪" + (status.used.coerceIn(0f, 9.99f) * 100).roundToInt()).let(::fixPercent), null, size = 40)
                }
            }
            Canvas(Modifier.fillMaxWidth().height(10.dp)) {
                val r = CornerRadius(size.height / 2)
                drawRoundRect(Color.White.copy(alpha = 0.07f), cornerRadius = r)
                val w = size.width * status.used.coerceIn(0f, 1f)
                if (w <= 0f) return@Canvas
                // Bars fill from the reading side: right in Arabic.
                val rtl = layoutDirection == LayoutDirection.Rtl
                val x = if (rtl) size.width - w else 0f
                val faint = color.copy(alpha = 0.25f)
                val brush = Brush.horizontalGradient(if (rtl) listOf(faint, color) else listOf(color, faint), x, x + w)
                drawRoundRect(color.copy(alpha = 0.18f), Offset(x - 3f, -3f), Size(w + 6f, size.height + 6f), CornerRadius(r.x + 3f))
                drawRoundRect(brush, Offset(x, 0f), Size(w, size.height), r)
            }
            Row(Modifier.fillMaxWidth().padding(top = 16.dp)) {
                HubGlass(Modifier.height(52.dp).testTag("maint_done_${item.id}"), onClick = onDone, radius = 26.dp,
                    contentAlignment = Alignment.Center) {
                    Text(stringResource(R.string.hub_maint_done), style = Hub.type.body, color = c.textStrong,
                        modifier = Modifier.padding(horizontal = 26.dp))
                }
            }
        }
    }
}

/** "٪84" in Latin digits reads "84%"; keep the sign on the number's left in both scripts. */
private fun fixPercent(s: String): String = if (s.any { it in '0'..'9' }) s.removePrefix("٪") + "%" else s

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

/** Clay art per item (PLAN §8 row 18), matched on the name in Arabic or English, then on km vs. days. */
fun maintArtName(item: MaintItem): String {
    val n = item.name.lowercase()
    return when {
        "زيت" in n || "oil" in n -> "oil"
        "فلتر" in n || "filter" in n -> "settings"
        "رخص" in n || "licen" in n -> "car"
        "تأمين" in n || "تامين" in n || "insur" in n -> "cal"
        item.everyKm == null -> "cal"
        else -> "maint"
    }
}

private fun maintArt(item: MaintItem): Pair<String, androidx.compose.ui.graphics.vector.ImageVector> =
    when (val a = maintArtName(item)) {
        "oil" -> a to HubIcons.Oil
        "settings" -> a to HubIcons.Settings
        "car" -> a to HubIcons.Car
        "cal" -> a to HubIcons.Cal
        else -> a to HubIcons.Wrench
    }

/** The four standard items a fresh install starts with (ids 1-4, nothing done yet). */
object MaintDefaults {
    fun items(oil: String, filter: String, licence: String, insurance: String): List<MaintItem> = listOf(
        MaintItem(1, oil, everyKm = 5_000, everyDays = 180, lastKm = null, lastAtMs = null),
        MaintItem(2, filter, everyKm = 10_000, everyDays = null, lastKm = null, lastAtMs = null),
        MaintItem(3, licence, everyKm = null, everyDays = 365, lastKm = null, lastAtMs = null),
        MaintItem(4, insurance, everyKm = null, everyDays = 365, lastKm = null, lastAtMs = null),
    )
}
