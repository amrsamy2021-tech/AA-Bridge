package dev.caraalink.hub.ui.phone

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import dev.caraalink.R
import dev.caraalink.hub.audio.eq.HubEq
import dev.caraalink.hub.ui.eq.EqPanel
import dev.caraalink.hub.ui.eq.presetLabelRes
import dev.caraalink.hub.ui.eq.rememberEqEditor
import dev.caraalink.hub.ui.theme.Hub
import dev.caraalink.hub.ui.theme.HubTheme

/** Phone side of the equalizer: on/off and the active preset here, the full panel (same as the car) in a dialog. */
@Composable
internal fun EqSettingsGroup(theme: Int) {
    val editor = rememberEqEditor()
    val s = editor.settings
    var open by remember { mutableStateOf(false) }

    SectionTitle(stringResource(R.string.hub_set_eq))
    Group {
        SwitchRow(stringResource(R.string.hub_set_eq), stringResource(s.presetLabelRes()), s.on, "hubset_eq_on") { on ->
            editor.update { it.copy(on = on) }
        }
        Divider()
        Row(Modifier.fillMaxWidth().padding(16.dp)) {
            Chip(stringResource(R.string.hub_set_eq_open), false, "hubset_eq_open", Modifier.weight(1f)) { open = true }
        }
    }
    if (open) {
        Dialog(onDismissRequest = { open = false }, properties = DialogProperties(usePlatformDefaultWidth = false)) {
            HubTheme(theme) {
                val status by HubEq.status.collectAsState()
                Box(Modifier.fillMaxSize().background(Hub.colors.backgroundBrush)) {
                    EqPanel(
                        editor.settings, editor::update, status, speedKmh = null, onBack = { open = false }, wide = false,
                        modifier = Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(16.dp),
                    )
                }
            }
        }
    }
}
