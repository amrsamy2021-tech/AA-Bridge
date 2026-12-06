package dev.caraalink.hub.ui.eq

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import dev.caraalink.R
import dev.caraalink.hub.audio.eq.EqPreset
import dev.caraalink.hub.audio.eq.EqSettings
import dev.caraalink.hub.audio.eq.HubEq
import dev.caraalink.hub.ui.theme.BackButton
import dev.caraalink.hub.ui.theme.Hub
import dev.caraalink.hub.ui.theme.HubChip
import dev.caraalink.hub.ui.theme.HubGlass
import dev.caraalink.hub.ui.theme.HubIcons
import dev.caraalink.hub.ui.trips.ScreenHeader

/** Knob colours from the mockup: amber bass, accent loudness, violet surround. */
private val BassColor = Color(0xFFF59E0B)
private val SurroundColor = Color(0xFFA78BFA)

/**
 * The equalizer (PLAN §8 row 28, mockup premium/eq_mockup.png). [wide] = the car's 1280 dp layout (curve beside
 * the knobs); otherwise one column for the phone dialog. Stateless: [settings] in, [onChange] out.
 */
@Composable
fun EqPanel(
    settings: EqSettings,
    onChange: ((EqSettings) -> EqSettings) -> Unit,
    status: HubEq.Status,
    speedKmh: Float?,
    onBack: (() -> Unit)?,
    wide: Boolean,
    modifier: Modifier = Modifier,
) {
    val c = Hub.colors
    Column(modifier.testTag("eq_panel"), verticalArrangement = Arrangement.spacedBy(if (wide) 18.dp else 12.dp)) {
        val subtitle = if (status.running && settings.on && status.target == HubEq.Target.NONE) stringResource(R.string.hub_eq_waiting)
        else stringResource(R.string.hub_eq_sub)
        val onOff: @Composable () -> Unit = {
            Text(
                stringResource(if (settings.on) R.string.hub_eq_on else R.string.hub_eq_off),
                style = Hub.type.label.copy(fontWeight = FontWeight.Bold), color = c.textStrong,
            )
            Spacer(Modifier.width(14.dp))
            EqSwitch(settings.on, "eq_on") { on -> onChange { it.copy(on = on) } }
        }
        if (wide) ScreenHeader(stringResource(R.string.hub_eq_title), onBack, subtitle = subtitle, trailing = onOff)
        else CompactHeader(subtitle, onBack, onOff)
        val showSurround = !status.running || status.surround
        if (wide) {
            Row(Modifier.fillMaxWidth().weight(1f), horizontalArrangement = Arrangement.spacedBy(20.dp)) {
                CurveCard(settings, onChange, Modifier.weight(1.55f).fillMaxSize())
                Column(Modifier.weight(1f).fillMaxSize(), verticalArrangement = Arrangement.spacedBy(16.dp)) {
                    KnobsCard(settings, onChange, showSurround)
                    SpeedCard(settings, onChange, speedKmh, Modifier.weight(1f))
                    BalanceCard(settings, onChange)
                }
            }
        } else {
            CurveCard(settings, onChange, Modifier.fillMaxWidth().height(520.dp))
            KnobsCard(settings, onChange, showSurround, knob = 92.dp)
            SpeedCard(settings, onChange, speedKmh, Modifier.height(300.dp), compact = true)
            BalanceCard(settings, onChange)
        }
    }
}

/** Phone header: smaller title on one line, switch and close below it. */
@Composable
private fun CompactHeader(subtitle: String, onBack: (() -> Unit)?, onOff: @Composable () -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(stringResource(R.string.hub_eq_title), style = Hub.type.heading, color = Hub.colors.textStrong, maxLines = 1)
        Text(subtitle, style = Hub.type.caption, color = Hub.colors.label)
        Row(verticalAlignment = Alignment.CenterVertically) {
            onOff()
            Spacer(Modifier.weight(1f))
            if (onBack != null) BackButton(onBack)
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun CurveCard(s: EqSettings, onChange: ((EqSettings) -> EqSettings) -> Unit, modifier: Modifier) {
    HubGlass(modifier) {
        Column(Modifier.fillMaxSize().padding(start = 18.dp, end = 18.dp, top = 16.dp, bottom = 10.dp)) {
            Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(stringResource(R.string.hub_eq_bands_hint), style = Hub.type.label, color = Hub.colors.muted, modifier = Modifier.weight(1f))
                Text(
                    stringResource(s.presetLabelRes()), style = Hub.type.label.copy(fontWeight = FontWeight.Bold),
                    color = Hub.colors.accent2, modifier = Modifier.testTag("eq_preset_name"),
                )
            }
            EqCurve(s.bands, s.on, { i, db -> onChange { it.withBand(i, db) } }, Modifier.fillMaxWidth().weight(1f))
            FlowRow(
                Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                EqPreset.entries.forEach { p ->
                    PresetChip(stringResource(p.labelRes()), s.preset == p.key, "eq_preset_${p.key}") { onChange { it.withPreset(p) } }
                }
            }
        }
    }
}

@Composable
private fun KnobsCard(s: EqSettings, onChange: ((EqSettings) -> EqSettings) -> Unit, surround: Boolean, knob: androidx.compose.ui.unit.Dp = 118.dp) {
    HubGlass(Modifier.fillMaxWidth()) {
        Row(Modifier.fillMaxWidth().padding(vertical = 18.dp, horizontal = 10.dp), horizontalArrangement = Arrangement.SpaceAround) {
            EqKnob(stringResource(R.string.hub_eq_bass), s.bass, BassColor, "eq_knob_bass", { v -> onChange { it.copy(bass = v) } }, knob)
            EqKnob(stringResource(R.string.hub_eq_loud), s.loudness, Hub.colors.accent2, "eq_knob_loud", { v -> onChange { it.copy(loudness = v) } }, knob)
            if (surround) {
                EqKnob(stringResource(R.string.hub_eq_surr), s.surround, SurroundColor, "eq_knob_surr", { v -> onChange { it.copy(surround = v) } }, knob)
            }
        }
    }
}

@Composable
private fun SpeedCard(s: EqSettings, onChange: ((EqSettings) -> EqSettings) -> Unit, speedKmh: Float?, modifier: Modifier, compact: Boolean = false) {
    HubGlass(modifier.fillMaxWidth()) {
        Column(Modifier.fillMaxSize().padding(horizontal = 22.dp, vertical = 16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                HubChip(HubIcons.Gauge, Hub.colors.go, size = 46.dp)
                Column(Modifier.weight(1f)) {
                    Text(
                        stringResource(R.string.hub_eq_speed), color = Hub.colors.textStrong, maxLines = 1,
                        style = (if (compact) Hub.type.label else Hub.type.body).copy(fontWeight = FontWeight.Bold),
                    )
                    Text(stringResource(R.string.hub_eq_speed_sub), style = Hub.type.caption, color = Hub.colors.muted)
                }
                EqSwitch(s.speedVolume, "eq_speed") { on -> onChange { it.copy(speedVolume = on) } }
            }
            SpeedVolumeBars(s.speedVolume, speedKmh, Modifier.fillMaxWidth().weight(1f))
            Text(
                stringResource(R.string.hub_eq_speed_axis), style = Hub.type.caption, color = Hub.colors.muted,
                modifier = Modifier.align(Alignment.CenterHorizontally),
            )
        }
    }
}

@Composable
private fun ColumnScope.BalanceCard(s: EqSettings, onChange: ((EqSettings) -> EqSettings) -> Unit) {
    HubGlass(Modifier.fillMaxWidth()) {
        BalanceSlider(
            s.balance, stringResource(R.string.hub_eq_left), stringResource(R.string.hub_eq_right),
            { v -> onChange { it.copy(balance = v) } },
            Modifier.fillMaxWidth().padding(horizontal = 22.dp, vertical = 14.dp),
        )
    }
}
