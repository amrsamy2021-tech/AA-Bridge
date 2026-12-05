package dev.caraalink.hub.ui.fuel

import androidx.compose.foundation.Canvas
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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import dev.caraalink.R
import dev.caraalink.hub.core.FuelFill
import dev.caraalink.hub.core.HubNavigator
import dev.caraalink.hub.core.HubServices
import dev.caraalink.hub.ui.LocalHubClock
import dev.caraalink.hub.ui.LocalHubSettings
import dev.caraalink.hub.ui.theme.Hub
import dev.caraalink.hub.ui.theme.HubCard
import dev.caraalink.hub.ui.theme.HubDimens
import dev.caraalink.hub.ui.theme.HubThemes
import dev.caraalink.hub.ui.theme.localDigits
import dev.caraalink.hub.ui.trips.ScreenHeader
import dev.caraalink.hub.ui.trips.dayLabel
import dev.caraalink.hub.ui.trips.whole
import kotlinx.coroutines.launch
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
    var adding by rememberSaveable { mutableStateOf(false) }

    Box(Modifier.fillMaxSize().testTag("hub_fuel")) {
        Column(Modifier.fillMaxSize().padding(HubDimens.ScreenPadding)) {
            ScreenHeader(stringResource(R.string.hub_title_fuel), onBack = { nav.back() }) {
                HubCard(Modifier.height(HubDimens.MinTouch).testTag("fuel_add"), onClick = { adding = true },
                    background = HubThemes.TileFuel, borderColor = HubThemes.TileFuel, contentAlignment = Alignment.Center) {
                    Text("⛽  " + stringResource(R.string.hub_fuel_add), style = Hub.type.heading, color = Color.White,
                        modifier = Modifier.padding(horizontal = 26.dp))
                }
            }
            Row(Modifier.fillMaxSize().padding(top = 14.dp), horizontalArrangement = Arrangement.spacedBy(HubDimens.Gap)) {
                Column(Modifier.width(400.dp).fillMaxHeight(), verticalArrangement = Arrangement.spacedBy(HubDimens.Gap)) {
                    HubCard(Modifier.fillMaxWidth().weight(1f), contentAlignment = Alignment.Center) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text(
                                per100?.let { localDigits(String.format(Locale.US, "%.1f", it)) } ?: stringResource(R.string.hub_fuel_unknown),
                                style = Hub.type.clock.copy(fontSize = Hub.type.clock.fontSize * 0.8f), color = Hub.colors.accent1,
                                modifier = Modifier.testTag("fuel_per100"),
                            )
                            Text(stringResource(R.string.hub_fuel_per100), style = Hub.type.heading, color = Hub.colors.muted)
                        }
                    }
                    HubCard(Modifier.fillMaxWidth().height(184.dp)) {
                        val last = FuelStats.lastFill(fills)
                        Column(Modifier.padding(horizontal = 22.dp, vertical = 18.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text(stringResource(R.string.hub_fuel_last), style = Hub.type.label, color = Hub.colors.muted)
                            if (last == null) {
                                Text(stringResource(R.string.hub_fuel_none), style = Hub.type.heading, color = Hub.colors.text)
                            } else {
                                Text(stringResource(R.string.hub_fuel_last_line, whole(last.liters), whole(last.priceEgp)),
                                    style = Hub.type.heading, color = Hub.colors.textStrong)
                                Text(dayLabel(last.atMs, LocalDate.now(clock), clock.zone), style = Hub.type.label, color = Hub.colors.subtle)
                            }
                        }
                    }
                }
                HubCard(Modifier.weight(1f).fillMaxHeight().testTag("fuel_chart")) {
                    Column(Modifier.padding(22.dp)) {
                        Text(stringResource(R.string.hub_fuel_monthly), style = Hub.type.heading, color = Hub.colors.textStrong)
                        Spacer(Modifier.height(10.dp))
                        SpendBars(FuelStats.monthlySpend(fills, YearMonth.now(clock), clock.zone))
                    }
                }
            }
        }
        if (adding) QuickAdd(onDone = { adding = false })
    }
}

@Composable
private fun SpendBars(months: List<Pair<YearMonth, Float>>) {
    val c = Hub.colors
    val locale = LocalConfiguration.current.locales[0] ?: Locale.getDefault()
    val max = (months.maxOfOrNull { it.second } ?: 0f).coerceAtLeast(1f)
    Row(Modifier.fillMaxSize(), horizontalArrangement = Arrangement.spacedBy(16.dp), verticalAlignment = Alignment.Bottom) {
        months.forEachIndexed { i, (month, egp) ->
            val isNow = i == months.lastIndex
            Column(Modifier.weight(1f).fillMaxHeight(), horizontalAlignment = Alignment.CenterHorizontally) {
                Text(if (egp > 0f) whole(egp) else "", style = Hub.type.label, color = if (isNow) c.accent1 else c.subtle)
                Canvas(Modifier.fillMaxWidth().weight(1f).padding(vertical = 6.dp)) {
                    val h = size.height * (egp / max)
                    drawRoundRect(c.track, Offset.Zero, size, CornerRadius(14f, 14f))
                    if (h > 0f) drawRoundRect(
                        if (isNow) c.accent1 else c.accent2.copy(alpha = 0.7f),
                        Offset(0f, size.height - h), Size(size.width, h), CornerRadius(14f, 14f),
                    )
                }
                Text(month.month.getDisplayName(TextStyle.SHORT, locale), style = Hub.type.label, color = c.muted, maxLines = 1)
            }
        }
    }
}

/** The car-screen form: big steppers instead of a keyboard. Saves a fill dated now. */
@Composable
private fun QuickAdd(onDone: () -> Unit) {
    val c = Hub.colors
    val settings = LocalHubSettings.current
    val clock = LocalHubClock.current
    val scope = rememberCoroutineScope()
    var liters by remember { mutableFloatStateOf(20f) }
    var price by remember { mutableFloatStateOf(FuelStats.clampPrice(settings.fuelPriceEgpPerL)) }
    var full by remember { mutableStateOf(true) }
    Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.6f)).testTag("fuel_quick_add"), contentAlignment = Alignment.Center) {
        HubCard(Modifier.width(820.dp), background = c.background.copy(alpha = 0.97f)) {
            Column(Modifier.padding(28.dp), verticalArrangement = Arrangement.spacedBy(18.dp)) {
                Text(stringResource(R.string.hub_fuel_add), style = Hub.type.title, color = c.textStrong)
                Stepper(stringResource(R.string.hub_fuel_liters), whole(liters), "liters",
                    listOf(-5f, -1f, 1f, 5f)) { liters = FuelStats.clampLiters(liters + it) }
                Stepper(stringResource(R.string.hub_fuel_price_l), localDigits(String.format(Locale.US, "%.2f", price)), "price",
                    listOf(-1f, -0.25f, 0.25f, 1f)) { price = FuelStats.clampPrice(price + it) }
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(18.dp)) {
                    HubCard(Modifier.size(HubDimens.MinTouch).testTag("fuel_full"), onClick = { full = !full },
                        background = if (full) c.accent1 else null, contentAlignment = Alignment.Center) {
                        Text(if (full) "✓" else "", style = Hub.type.heading, color = c.background)
                    }
                    Text(stringResource(R.string.hub_fuel_full), style = Hub.type.heading, color = c.text, modifier = Modifier.weight(1f))
                    Text(stringResource(R.string.hub_fuel_total, whole(liters * price)), style = Hub.type.heading, color = c.accent1)
                }
                Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                    HubCard(Modifier.weight(1f).height(HubDimens.MinTouch).testTag("fuel_cancel"), onClick = onDone,
                        contentAlignment = Alignment.Center) {
                        Text(stringResource(R.string.hub_cancel), style = Hub.type.heading, color = c.text)
                    }
                    HubCard(Modifier.weight(1f).height(HubDimens.MinTouch).testTag("fuel_save"), background = c.accent1,
                        contentAlignment = Alignment.Center, onClick = {
                            val now = clock.millis()
                            scope.launch {
                                HubServices.fuel.add(FuelFill(now, now, liters, liters * price, odometerKm = null, full = full))
                            }
                            onDone()
                        }) {
                        Text(stringResource(R.string.hub_save), style = Hub.type.heading, color = c.background)
                    }
                }
            }
        }
    }
}

@Composable
private fun Stepper(label: String, value: String, tag: String, steps: List<Float>, onStep: (Float) -> Unit) {
    val c = Hub.colors
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Text(label, style = Hub.type.heading, color = c.muted, modifier = Modifier.width(200.dp))
        steps.take(2).forEach { s -> StepButton(s, "${tag}_$s", onStep) }
        Text(value, style = Hub.type.display, color = c.textStrong, textAlign = TextAlign.Center,
            modifier = Modifier.weight(1f).testTag("${tag}_value"))
        steps.drop(2).forEach { s -> StepButton(s, "${tag}_$s", onStep) }
    }
}

@Composable
private fun StepButton(step: Float, tag: String, onStep: (Float) -> Unit) {
    val text = (if (step > 0) "+" else "−") + localDigits(
        if (step % 1f == 0f) Math.abs(step).toInt().toString() else String.format(Locale.US, "%.2f", Math.abs(step)),
    )
    HubCard(Modifier.size(width = 88.dp, height = HubDimens.MinTouch).testTag(tag), onClick = { onStep(step) },
        contentAlignment = Alignment.Center) {
        Text(text, style = Hub.type.heading, color = Hub.colors.textStrong)
    }
}
