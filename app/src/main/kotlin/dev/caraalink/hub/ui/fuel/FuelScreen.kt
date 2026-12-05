package dev.caraalink.hub.ui.fuel

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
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
import androidx.compose.ui.graphics.Brush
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
    val locale = LocalConfiguration.current.locales[0] ?: Locale.getDefault()
    var adding by rememberSaveable { mutableStateOf(false) }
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
                    HubGlass(Modifier.fillMaxWidth().height(170.dp)) {
                        val last = FuelStats.lastFill(fills)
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
        if (adding) QuickAdd(onDone = { adding = false })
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
        Row(Modifier.fillMaxSize(), horizontalArrangement = Arrangement.spacedBy(28.dp), verticalAlignment = Alignment.Bottom) {
            months.forEachIndexed { i, (month, egp) ->
                val color = when (i) {
                    months.lastIndex -> c.accent1
                    peak -> c.accent2
                    else -> null
                }
                Column(Modifier.weight(1f).fillMaxHeight(), horizontalAlignment = Alignment.CenterHorizontally) {
                    Canvas(Modifier.fillMaxWidth().weight(1f)) {
                        val frac = egp / max
                        val h = (size.height - 34.dp.toPx()) * frac
                        if (egp <= 0f) return@Canvas
                        val top = size.height - h
                        val r = CornerRadius(10.dp.toPx())
                        val bw = size.width * 0.5f
                        val left = (size.width - bw) / 2
                        if (color != null) {
                            listOf(16f to 0.08f, 9f to 0.14f).forEach { (g, a) ->
                                drawRoundRect(color.copy(alpha = a), Offset(left - g, top - g), Size(bw + 2 * g, h + g), CornerRadius(r.x + g))
                            }
                        }
                        val brush = if (color != null) Brush.verticalGradient(listOf(color, color.copy(alpha = 0.35f)), top, size.height)
                        else Brush.verticalGradient(listOf(Color(0xFF3A4048), Color(0xFF1E2228)), top, size.height)
                        drawRoundRect(brush, Offset(left, top), Size(bw, h), r)
                        // Value above the bar.
                    }
                    Text(month.month.getDisplayName(TextStyle.FULL_STANDALONE, locale), style = Hub.type.caption, color = c.label,
                        maxLines = 1, modifier = Modifier.padding(top = 8.dp))
                }
            }
        }
        // Values sit above each bar; laid out in a second row so text is not drawn on the canvas.
        Row(Modifier.fillMaxSize().padding(bottom = 34.dp), horizontalArrangement = Arrangement.spacedBy(28.dp)) {
            months.forEach { (_, egp) ->
                Box(Modifier.weight(1f).fillMaxHeight()) {
                    if (egp > 0f) {
                        val frac = egp / max
                        Column(Modifier.fillMaxSize()) {
                            Box(Modifier.fillMaxWidth().weight((1f - frac).coerceAtLeast(0.001f)), contentAlignment = Alignment.BottomCenter) {
                                Text(grouped(egp), style = Hub.type.caption, color = c.textStrong, modifier = Modifier.padding(bottom = 6.dp))
                            }
                            Box(Modifier.weight(frac.coerceAtLeast(0.001f)))
                        }
                    }
                }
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
    Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.66f)).testTag("fuel_quick_add"), contentAlignment = Alignment.Center) {
        HubGlass(Modifier.width(840.dp)) {
            Column(Modifier.padding(30.dp), verticalArrangement = Arrangement.spacedBy(18.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                    HubChip(HubIcons.Fuel, HubThemes.TileFuel)
                    Text(stringResource(R.string.hub_fuel_add), style = Hub.type.title, color = c.textStrong)
                }
                Stepper(stringResource(R.string.hub_fuel_liters), whole(liters), "liters",
                    listOf(-5f, -1f, 1f, 5f)) { liters = FuelStats.clampLiters(liters + it) }
                Stepper(stringResource(R.string.hub_fuel_price_l), localDigits(String.format(Locale.US, "%.2f", price)), "price",
                    listOf(-1f, -0.25f, 0.25f, 1f)) { price = FuelStats.clampPrice(price + it) }
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(18.dp)) {
                    HubGlass(Modifier.size(HubDimens.MinTouch).testTag("fuel_full"), onClick = { full = !full },
                        hot = if (full) c.accent1 else null, radius = HubDimens.CardRadiusSmall, contentAlignment = Alignment.Center) {
                        if (full) Text("✓", style = Hub.type.heading, color = c.textStrong)
                    }
                    Text(stringResource(R.string.hub_fuel_full), style = Hub.type.heading, color = c.text, modifier = Modifier.weight(1f))
                    BigValue(grouped(liters * price), stringResource(R.string.hub_egp_unit), size = 40)
                }
                Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                    HubGlass(Modifier.weight(1f).height(HubDimens.MinTouch + 8.dp).testTag("fuel_cancel"), onClick = onDone,
                        radius = HubDimens.CardRadiusSmall, contentAlignment = Alignment.Center) {
                        Text(stringResource(R.string.hub_cancel), style = Hub.type.heading, color = c.text)
                    }
                    HubPrimaryButton(
                        onClick = {
                            val now = clock.millis()
                            scope.launch { HubServices.fuel.add(FuelFill(now, now, liters, liters * price, odometerKm = null, full = full)) }
                            onDone()
                        },
                        color = HubThemes.TileFuel, sheen = false,
                        modifier = Modifier.weight(1f).height(HubDimens.MinTouch + 8.dp).testTag("fuel_save"),
                    ) {
                        Text(stringResource(R.string.hub_save), style = Hub.type.heading, color = Color.White)
                    }
                }
            }
        }
    }
}

@Composable
private fun Stepper(label: String, value: String, tag: String, steps: List<Float>, onStep: (Float) -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Text(label, style = Hub.type.heading, color = Hub.colors.label, modifier = Modifier.width(190.dp))
        steps.take(2).forEach { s -> StepButton(s, "${tag}_$s", onStep) }
        Box(Modifier.weight(1f).testTag("${tag}_value"), contentAlignment = Alignment.Center) {
            BigValue(value, null, size = 52)
        }
        steps.drop(2).forEach { s -> StepButton(s, "${tag}_$s", onStep) }
    }
}

@Composable
private fun StepButton(step: Float, tag: String, onStep: (Float) -> Unit) {
    val text = (if (step > 0) "+" else "−") + localDigits(
        if (step % 1f == 0f) Math.abs(step).toInt().toString() else String.format(Locale.US, "%.2f", Math.abs(step)),
    )
    HubGlass(Modifier.size(width = 92.dp, height = HubDimens.MinTouch).testTag(tag), onClick = { onStep(step) },
        radius = HubDimens.CardRadiusSmall, contentAlignment = Alignment.Center) {
        Text(text, style = Hub.type.heading, color = Hub.colors.textStrong, textAlign = TextAlign.Center)
    }
}
