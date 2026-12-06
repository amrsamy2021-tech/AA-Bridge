package dev.caraalink.hub.ui.fuel

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.preference.PreferenceManager
import dev.caraalink.R
import dev.caraalink.hub.core.FuelFill
import dev.caraalink.hub.core.HubServices
import dev.caraalink.hub.ui.LocalHubClock
import dev.caraalink.hub.ui.theme.Hub
import dev.caraalink.hub.ui.theme.HubDimens
import dev.caraalink.hub.ui.theme.HubGlass
import dev.caraalink.hub.ui.trips.ClayTile
import dev.caraalink.hub.ui.theme.HubIcons
import dev.caraalink.hub.ui.theme.HubPrimaryButton
import dev.caraalink.hub.ui.theme.HubThemes
import dev.caraalink.hub.ui.theme.hubClickable
import dev.caraalink.hub.ui.theme.localDigits
import dev.caraalink.hub.ui.theme.tightLine
import dev.caraalink.hub.ui.trips.BigValue
import dev.caraalink.hub.ui.trips.grouped
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.util.Locale

/** Sizes of the refuel sheet: the car screen (1280×720 canvas) or a phone ([dense]). */
private class RefuelDims(dense: Boolean) {
    val pad: Dp = if (dense) 18.dp else 30.dp
    val gap: Dp = if (dense) 12.dp else 14.dp
    val gradeH: Dp = if (dense) 84.dp else 100.dp
    val gradeSize: Int = if (dense) 34 else 44
    val stepBtn: Dp = if (dense) 56.dp else 74.dp
    val amountSize: Int = if (dense) 56 else 72
    val chipH: Dp = if (dense) 46.dp else 54.dp
    val saveH: Dp = if (dense) 64.dp else 76.dp
    val chip: Dp = if (dense) 44.dp else 52.dp
}

/**
 * Whole refuel flow (PLAN 8 #11) for the car and the phone: the form, then saving through [HubServices.fuel]
 * with the GPS odometer, then a 2 s "اتسجلت" card, then [onDone]. [edit] = an existing fill to change.
 */
@Composable
fun RefuelFlow(onDone: () -> Unit, modifier: Modifier = Modifier, edit: FuelFill? = null, dense: Boolean = false) {
    val context = LocalContext.current
    val prefs = remember { PreferenceManager.getDefaultSharedPreferences(context) }
    val clock = LocalHubClock.current
    val scope = rememberCoroutineScope()
    val fills by HubServices.fuel.fills.collectAsState(initial = emptyList())
    val trips by HubServices.trips.trips.collectAsState(initial = emptyList())
    // Odometer from the fills before this one, so editing a fill doesn't count it as its own anchor.
    val odometer = Refuel.odometerKm(fills.filter { it.id != edit?.id }, trips)
    var draft by remember { mutableStateOf(if (edit != null) Refuel.editDraft(prefs, edit) else Refuel.newDraft(prefs)) }
    var saved by remember { mutableStateOf<FuelFill?>(null) }

    Box(modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.66f)).testTag("fuel_quick_add"), contentAlignment = Alignment.Center) {
        val done = saved
        if (done == null) {
            RefuelSheet(
                draft, odometer, dense, isEdit = edit != null,
                onChange = { draft = it },
                priceOf = { Refuel.price(prefs, it) },
                onClose = onDone,
                onSave = {
                    val fill = draft.toFill(clock.millis(), odometer)
                    Refuel.remember(prefs, fill.id, draft.grade)
                    scope.launch { HubServices.fuel.add(fill) }
                    saved = fill
                },
            )
        } else {
            RefuelSaved(done, draft.grade, dense)
            LaunchedEffect(done) { delay(2000); onDone() }
        }
    }
}

@Composable
private fun RefuelSheet(
    draft: RefuelDraft, odometer: Float?, dense: Boolean, isEdit: Boolean,
    onChange: (RefuelDraft) -> Unit, priceOf: (FuelGrade) -> Float, onClose: () -> Unit, onSave: () -> Unit,
) {
    val c = Hub.colors
    val d = remember(dense) { RefuelDims(dense) }
    val fuel = HubThemes.TileFuel
    HubGlass(if (dense) Modifier.fillMaxWidth().padding(10.dp) else Modifier.width(760.dp)) {
        Column(Modifier.padding(d.pad), verticalArrangement = Arrangement.spacedBy(d.gap)) {
            // Header: chip + title on the reading side, close on the far side.
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                ClayTile("fuel", HubIcons.Fuel, fuel.copy(alpha = 0.14f), size = d.chip, radius = d.chip * 0.3f)
                Column(Modifier.weight(1f)) {
                    Text(
                        stringResource(if (isEdit) R.string.hub_refuel_edit else R.string.hub_refuel_new),
                        style = if (dense) Hub.type.heading else Hub.type.title, color = c.textStrong,
                    )
                    Text(
                        if (odometer != null) stringResource(R.string.hub_refuel_odo, grouped(odometer)) else stringResource(R.string.hub_refuel_odo_none),
                        style = Hub.type.caption.copy(fontSize = if (dense) 13.sp else 16.sp), color = c.label, modifier = Modifier.testTag("fuel_odo"),
                    )
                }
                Box(
                    Modifier.size(if (dense) 44.dp else 52.dp).clip(CircleShape).background(c.track)
                        .hubClickable(onClick = onClose).testTag("fuel_cancel"),
                    contentAlignment = Alignment.Center,
                ) { Text("✕", style = Hub.type.body, color = c.text) }
            }

            // Grade: 92 / 95 with their price per litre.
            Row(horizontalArrangement = Arrangement.spacedBy(d.gap)) {
                FuelGrade.entries.forEach { g ->
                    val on = draft.grade == g
                    HubGlass(
                        Modifier.weight(1f).height(d.gradeH).testTag("fuel_grade_${g.key}"),
                        onClick = { onChange(draft.grade(g, priceOf(g))) },
                        hot = if (on) fuel else null, radius = HubDimens.CardRadiusSmall, contentAlignment = Alignment.Center,
                    ) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            BigValue(localDigits(g.key), null, size = d.gradeSize, color = if (on) c.textStrong else c.subtle)
                            Text(
                                stringResource(R.string.hub_refuel_per_l, price(if (on) draft.pricePerL else priceOf(g))),
                                style = Hub.type.caption.copy(fontSize = if (dense) 13.sp else 15.sp), color = c.label,
                            )
                        }
                    }
                }
            }

            // Money or litres.
            Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                val shape = RoundedCornerShape(50)
                Row(
                    Modifier.clip(shape).background(c.track).border(1.dp, c.cardBorder, shape).padding(4.dp),
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Segment(stringResource(R.string.hub_refuel_by_money), draft.byMoney, "fuel_mode_money", dense) { onChange(draft.mode(true)) }
                    Segment(stringResource(R.string.hub_refuel_by_liters), !draft.byMoney, "fuel_mode_liters", dense) { onChange(draft.mode(false)) }
                }
            }

            // − amount + (RTL: the first child is on the right, like the prototype).
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                RoundStep("−", "fuel_minus", d.stepBtn) { onChange(draft.step(false)) }
                Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                    BigValue(
                        if (draft.byMoney) grouped(draft.amount) else liters(draft.amount),
                        stringResource(if (draft.byMoney) R.string.hub_egp_unit else R.string.hub_fuel_liters),
                        size = d.amountSize, modifier = Modifier.testTag("fuel_amount"),
                    )
                    Text(
                        if (draft.byMoney) stringResource(R.string.hub_refuel_equals_l, liters(draft.liters))
                        else stringResource(R.string.hub_refuel_equals_egp, grouped(draft.egp)),
                        style = Hub.type.body.copy(fontSize = if (dense) 17.sp else 22.sp), color = fuel,
                        modifier = Modifier.testTag("fuel_other"),
                    )
                }
                RoundStep("+", "fuel_plus", d.stepBtn) { onChange(draft.step(true)) }
            }

            // Quick amounts + full tank.
            val chips = if (draft.byMoney) Refuel.EGP_CHIPS else Refuel.L_CHIPS
            val chipRow: @Composable (Modifier) -> Unit = { m ->
                Row(m, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    chips.forEach { v ->
                        QuickChip(
                            if (draft.byMoney) stringResource(R.string.hub_refuel_egp_chip, grouped(v)) else stringResource(R.string.hub_refuel_l_chip, liters(v)),
                            on = draft.amount == v, tag = "fuel_chip_${v.toInt()}", height = d.chipH, modifier = Modifier.weight(1f),
                        ) { onChange(draft.copy(amount = v)) }
                    }
                }
            }
            val fullChip: @Composable (Modifier) -> Unit = { m ->
                QuickChip("⛽ " + stringResource(R.string.hub_refuel_full), on = draft.full, tag = "fuel_full", height = d.chipH, modifier = m) {
                    onChange(draft.copy(full = !draft.full))
                }
            }
            if (dense) {
                chipRow(Modifier.fillMaxWidth())
                fullChip(Modifier.fillMaxWidth())
            } else {
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    chipRow(Modifier.weight(1f))
                    fullChip(Modifier.width(170.dp))
                }
            }

            HubPrimaryButton(
                onClick = onSave, color = fuel, sheen = false,
                modifier = Modifier.fillMaxWidth().height(d.saveH).testTag("fuel_save"),
            ) {
                val st = if (dense) Hub.type.heading else Hub.type.title
                Text(stringResource(R.string.hub_refuel_save), style = st, color = Color.White,
                    modifier = Modifier.tightLine((st.fontSize.value * 1.4f).dp))
            }
        }
    }
}

/** "اتسجلت ✓" with what was saved and the GPS odometer; shown for 2 s. */
@Composable
private fun RefuelSaved(fill: FuelFill, grade: FuelGrade, dense: Boolean) {
    val c = Hub.colors
    HubGlass(if (dense) Modifier.fillMaxWidth().padding(10.dp).testTag("fuel_saved") else Modifier.width(760.dp).testTag("fuel_saved")) {
        Column(
            Modifier.fillMaxWidth().padding(vertical = if (dense) 24.dp else 36.dp, horizontal = 24.dp),
            horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(if (dense) 10.dp else 14.dp),
        ) {
            ClayTile("fuel", HubIcons.Fuel, c.go.copy(alpha = 0.16f), size = if (dense) 64.dp else 96.dp, radius = if (dense) 20.dp else 28.dp)
            Text(stringResource(R.string.hub_refuel_saved) + " ✓", style = if (dense) Hub.type.title else Hub.type.headline, color = c.textStrong)
            Text(
                stringResource(R.string.hub_refuel_saved_line, localDigits(grade.key), liters(fill.liters), grouped(fill.priceEgp)),
                style = Hub.type.body.copy(fontSize = if (dense) 17.sp else 24.sp), color = c.subtle, textAlign = TextAlign.Center,
            )
            fill.odometerKm?.let {
                Text(stringResource(R.string.hub_refuel_saved_odo, grouped(it)), style = Hub.type.caption, color = c.label, textAlign = TextAlign.Center)
            }
        }
    }
}

@Composable
private fun Segment(text: String, on: Boolean, tag: String, dense: Boolean, onClick: () -> Unit) {
    val shape = RoundedCornerShape(50)
    Box(
        Modifier.widthIn(min = if (dense) 110.dp else 140.dp).height(if (dense) 40.dp else 46.dp).clip(shape)
            .background(if (on) Brush.horizontalGradient(listOf(Hub.colors.accent1, Hub.colors.accent1.copy(alpha = 0.7f))) else Brush.linearGradient(listOf(Color.Transparent, Color.Transparent)))
            .hubClickable(onClick = onClick).testTag(tag),
        contentAlignment = Alignment.Center,
    ) {
        Text(text, style = Hub.type.label, color = if (on) Color.White else Hub.colors.label, modifier = Modifier.padding(horizontal = 18.dp))
    }
}

@Composable
private fun RoundStep(text: String, tag: String, size: Dp, onClick: () -> Unit) {
    HubGlass(Modifier.size(size).testTag(tag), onClick = onClick, radius = size / 2, contentAlignment = Alignment.Center) {
        Text(text, style = Hub.type.title, color = Hub.colors.textStrong, textAlign = TextAlign.Center,
            modifier = Modifier.tightLine((Hub.type.title.fontSize.value * 1.1f).dp))
    }
}

@Composable
private fun QuickChip(text: String, on: Boolean, tag: String, height: Dp, modifier: Modifier, onClick: () -> Unit) {
    val c = Hub.colors
    val shape = RoundedCornerShape(16.dp)
    Box(
        modifier.height(height).clip(shape)
            .background(if (on) HubThemes.TileFuel else c.track)
            .hubClickable(onClick = onClick).testTag(tag),
        contentAlignment = Alignment.Center,
    ) {
        Text(text, style = Hub.type.label, color = if (on) Color(0xFF1A1208) else c.text, maxLines = 1, modifier = Modifier.padding(horizontal = 8.dp))
    }
}

@Composable
private fun liters(v: Float): String = localDigits(String.format(Locale.US, "%.1f", v))

@Composable
private fun price(v: Float): String = localDigits(String.format(Locale.US, "%.2f", v))
