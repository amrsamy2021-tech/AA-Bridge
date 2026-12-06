package dev.caraalink.hub.ui.phone

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.caraalink.R
import dev.caraalink.hub.core.HubSettings
import dev.caraalink.ui.theme.Dash

/** Phone settings for FEATURES-v3 wave 1: day/night mode, Ramadan theme, night dim, adhkar, smart Welcome, meter warning. */
@Composable
internal fun SmartDaySettingsGroup(s: HubSettingsStore, v: HubSettings.Values, update: (() -> Unit) -> Unit) {
    SectionTitle(stringResource(R.string.hub_sd_title))
    Group {
        Label(stringResource(R.string.hub_sd_theme_mode))
        Row(Modifier.padding(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf(
                HubSettings.ThemeMode.AUTO to R.string.hub_sd_mode_auto,
                HubSettings.ThemeMode.DAY to R.string.hub_sd_mode_day,
                HubSettings.ThemeMode.NIGHT to R.string.hub_sd_mode_night,
            ).forEach { (mode, res) ->
                Chip(stringResource(res), v.themeMode == mode, "hubset_mode_${mode.key}", Modifier.weight(1f)) {
                    update { s.setThemeMode(mode) }
                }
            }
        }
        Caption(stringResource(R.string.hub_sd_mode_hint))
        Divider()
        SwitchRow(stringResource(R.string.hub_sd_day_light), stringResource(R.string.hub_sd_day_light_hint), v.dayLight, "hubset_day_light") { on ->
            update { s.setDayLight(on) }
        }
        Divider()
        StepperRow(
            stringResource(R.string.hub_sd_night_dim), stringResource(R.string.hub_sd_percent, v.nightDimPercent.toString()), "hubset_night_dim",
            onMinus = { update { s.setNightDim(v.nightDimPercent - 5) } }, onPlus = { update { s.setNightDim(v.nightDimPercent + 5) } },
        )
        Divider()
        SwitchRow(stringResource(R.string.hub_sd_ramadan), stringResource(R.string.hub_sd_ramadan_hint), v.ramadanTheme, "hubset_ramadan") { on ->
            update { s.setRamadanTheme(on) }
        }
        Divider()
        SwitchRow(stringResource(R.string.hub_sd_adhkar), stringResource(R.string.hub_sd_adhkar_hint), v.adhkarOn, "hubset_adhkar") { on ->
            update { s.setAdhkar(on) }
        }
        Divider()
        SwitchRow(
            stringResource(R.string.hub_sd_welcome_smart), stringResource(R.string.hub_sd_welcome_smart_hint), v.welcomeSmart, "hubset_welcome_smart",
        ) { on -> update { s.setWelcomeSmart(on) } }
        Divider()
        StepperRow(
            stringResource(R.string.hub_sd_meter_warn), stringResource(R.string.hub_sd_minutes, v.parkMeterWarnMin.toString()), "hubset_meter_warn",
            onMinus = { update { s.setParkMeterWarn(v.parkMeterWarnMin - 5) } }, onPlus = { update { s.setParkMeterWarn(v.parkMeterWarnMin + 5) } },
        )
    }
}

@Composable
private fun Caption(text: String) {
    Text(
        text, color = Dash.Muted, fontSize = 13.sp,
        modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 6.dp, bottom = 12.dp),
    )
}
