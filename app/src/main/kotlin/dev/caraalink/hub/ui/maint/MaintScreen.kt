package dev.caraalink.hub.ui.maint

import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import dev.caraalink.R
import dev.caraalink.hub.core.HubNavigator
import dev.caraalink.hub.ui.theme.HubPlaceholder

/** Entry point for this screen (WS4 builds it). Keep the signature: HubRoot calls it. */
@Composable
fun MaintScreen(nav: HubNavigator) {
    HubPlaceholder(stringResource(R.string.hub_title_maint), stringResource(R.string.hub_note_maint)) { nav.back() }
}
