package dev.caraalink.hub.ui.parked

import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import dev.caraalink.R
import dev.caraalink.hub.core.HubNavigator
import dev.caraalink.hub.ui.theme.HubPlaceholder

/** Entry point for this screen (WS4 builds it). Keep the signature: HubRoot calls it. */
@Composable
fun ParkedScreen(nav: HubNavigator) {
    HubPlaceholder(stringResource(R.string.hub_title_parked), stringResource(R.string.hub_note_parked)) { nav.back() }
}
