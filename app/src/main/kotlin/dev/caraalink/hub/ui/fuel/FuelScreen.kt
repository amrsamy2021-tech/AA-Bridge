package dev.caraalink.hub.ui.fuel

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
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
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import dev.caraalink.R
import dev.caraalink.hub.core.FuelFill
import dev.caraalink.hub.core.HubNavigator
import dev.caraalink.hub.core.HubServices
import dev.caraalink.hub.ui.LocalHubClock
import dev.caraalink.hub.ui.theme.Hub
import dev.caraalink.hub.ui.theme.HubChip
import dev.caraalink.hub.ui.theme.HubDimens
import dev.caraalink.hub.ui.theme.HubGlass
import dev.caraalink.hub.ui.theme.HubIcon
import dev.caraalink.hub.ui.theme.HubIcons
import dev.caraalink.hub.ui.theme.HubPrimaryButton
import dev.caraalink.hub.ui.theme.HubThemes
import dev.caraalink.hub.ui.theme.localDigits
import dev.caraalink.hub.ui.trips.BigValue
import dev.caraalink.hub.ui.trips.ScreenHeader
import dev.caraalink.hub.ui.trips.dayLabel
import dev.caraalink.hub.ui.trips.grouped
import dev.caraalink.hub.ui.trips.whole
import java.time.LocalDate
import java.time.YearMonth
import java.time.format.TextStyle
import java.util.Locale

/** Fuel: L/100 km, last fill, six months of spend, and "فوّلت دلوقتي" to log a fill from the car. */
@Composable
fun FuelScreen(nav: HubNavigator) {
    val fills by HubServices.fuel.fills.collectAsState(initial = emptyList())
    val per100 by HubServices.fuel.litersPer100.collectAsState(initial = null)
    val clock = LocalHubClock.current
    val locale = LocalConfiguration.current.locales[0] ?: Locale.getDefault()
    var adding by rememberSaveable { mutableStateOf(false) }
    var editing by remember { mutableStateOf<FuelFill?>(null) }
    val months = FuelStats.monthlySpend(fills, YearMonth.now(clock), clock.zone)
    val c = Hub.colors

    Box(Modifier.fillMaxSize().testTag("hub_fuel")) {
        Column(Modifier.fillMaxSize().padding(HubDimens.ScreenPadding)) {
            ScreenHeader(
                stringResource(R.string.hub_title_fuel), onBack = { nav.back() },
                subtitle = stringResource(R.string.hub_fuel_subtitle, YearMonth.now(clock).month.getDisplayName(TextStyle.FULL_STANDALONE, locale)),
            )
            Row(Modifier.fillMaxSize().padding(top = 18.dp), horizontalArrangement = Arrangement.spacedBy(HubDimens.Gap)) {
                // RTL: chart on the reading side, the numbers and the button on the far side (prototype).
                HubGlass(Modifier.weight(1f).fillMaxHeight().testTag("fuel_chart")) {
                    Column(Modifier.fillMaxSize().padding(26.dp)) {
                        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                            Text(stringResource(R.string.hub_fuel_monthly), style = Hub.type.body, color = c.label, modifier = Modifier.weight(1f))
                            FuelStats.average(months)?.let { BigValue(grouped(it), stringResource(R.string.hub_fuel_avg), size = 28) }
                        }
                        SpendBars(months, Modifier.weight(1f).padding(top = 18.dp))
                    }
                }
                Column(Modifier.width(468.dp).fillMaxHeight(), verticalArrangement = Arrangement.spacedBy(HubDimens.Gap)) {
                    HubGlass(Modifier.fillMaxWidth().weight(1f), contentAlignment = Alignment.Center) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            BigValue(
                                per100?.let { localDigits(String.format(Locale.US, "%.1f", it)) } ?: stringResource(R.string.hub_fuel_unknown),
                                null, size = 96, color = c.accent1, modifier = Modifier.testTag("fuel_per100"),
                            )
                            Text(stringResource(R.string.hub_fuel_per100), style = Hub.type.body, color = c.label)
                        }
                    }
                    val last = FuelStats.lastFill(fills)
                    // Tapping the last fill opens it for editing.
                    HubGlass(Modifier.fillMaxWidth().height(170.dp).testTag("fuel_last"), onClick = last?.let { { editing = it } }) {
                        Row(Modifier.fillMaxSize().padding(horizontal = 24.dp), verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                            HubChip(HubIcons.Fuel, HubThemes.TileFuel)
                            Column(Modifier.weight(1f)) {
                                Text(
                                    if (last == null) stringResource(R.string.hub_fuel_last)
                                    else stringResource(R.string.hub_fuel_last_when, dayLabel(last.atMs, LocalDate.now(clock), clock.zone)),
                                    style = Hub.type.caption, color = c.label,
                                )
                                Text(
                                    if (last == null) stringResource(R.string.hub_fuel_none)
                                    else stringResource(R.string.hub_fuel_last_line, whole(last.liters), grouped(last.priceEgp)),
                                    style = Hub.type.heading, color = c.textStrong,
                                )
                            }
                        }
                    }
                    HubPrimaryButton(onClick = { adding = true }, color = HubThemes.TileFuel,
                        modifier = Modifier.fillMaxWidth().height(124.dp).testTag("fuel_add")) {
                        HubIcon(HubIcons.Fuel, tint = Color.White, size = 28.dp)
                        Text("  " + stringResource(R.string.hub_fuel_add), style = Hub.type.heading, color = Color.White)
                    }
                }
            }
        }
        if (adding) RefuelFlow(onDone = { adding = false })
        editing?.let { f -> RefuelFlow(onDone = { editing = null }, edit = f) }
    }
}

/** Monthly spend bars: this month in accent one, the biggest month in accent two (both glowing), the rest grey. */
@Composable
private fun SpendBars(months: List<Pair<YearMonth, Float>>, modifier: Modifier) {
    val c = Hub.colors
    val locale = LocalConfiguration.current.locales[0] ?: Locale.getDefault()
    val max = (months.maxOfOrNull { it.second } ?: 0f).coerceAtLeast(1f)
    val peak = months.indexOfFirst { it.second == max }
    Box(modifier.fillMaxWidth()) {
        Canvas(Modifier.fillMaxSize().padding(bottom = 34.dp)) {
            for (k in 1..5) {
                val y = size.height * k / 6f
                drawLine(Color.White.copy(alpha = 0.04f), Offset(0f, y), Offset(size.width, y), 1f)
            }
        }
        Row(Modifier.fillMaxSize(), horizontalArrangement = Arrangement.spacedBy(28.dp)) {
            months.forEachIndexed { i, (month, egp) ->
                val color = when (i) {
                    months.lastIndex -> c.accent1
                    peak -> c.accent2
                    else -> null
                }
                Column(Modifier.weight(1f).fillMaxHeight(), horizontalAlignment = Alignment.CenterHorizontally) {
                    BoxWithConstraints(Modifier.fillMaxWidth().weight(1f)) {
                        val barH = (maxHeight - 34.dp) * (egp / max)
                        if (egp > 0f) {
                            Canvas(Modifier.align(Alignment.BottomCenter).fillMaxWidth().height(barH)) { bar(color) }
                            Text(grouped(egp), style = Hub.type.caption, color = if (color != null) c.textStrong else c.label,
                                modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = barH + 8.dp))
                        }
                    }
                    Text(month.month.getDisplayName(TextStyle.FULL_STANDALONE, locale), style = Hub.type.caption, color = c.label,
                        maxLines = 1, modifier = Modifier.padding(top = 8.dp))
                }
            }
        }
    }
}

/** One bar, half the slot wide: coloured with a soft glow, or neutral grey. */
private fun androidx.compose.ui.graphics.drawscope.DrawScope.bar(color: Color?) {
    val bw = size.width * 0.5f
    val left = (size.width - bw) / 2
    val r = 10.dp.toPx()
    if (color != null) {
        for (k in 8 downTo 1) {
            val g = k * 2.2f.dp.toPx()
            drawRoundRect(color.copy(alpha = 0.035f), Offset(left - g, -g * 0.6f), Size(bw + 2 * g, size.height + g * 0.6f), CornerRadius(r + g))
        }
    }
    val brush = if (color != null) Brush.verticalGradient(listOf(color, color.copy(alpha = 0.35f)))
    else Brush.verticalGradient(listOf(Color(0xFF3A4048), Color(0xFF1E2228)))
    drawRoundRect(brush, Offset(left, 0f), Size(bw, size.height), CornerRadius(r))
}
