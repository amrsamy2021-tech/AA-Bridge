package dev.caraalink.hub.ui.prayer

import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import dev.caraalink.R
import dev.caraalink.hub.core.HubNavigator
import dev.caraalink.hub.ui.theme.HubPlaceholder

/** Entry point for this screen (WS2 builds it). Keep the signature: HubRoot calls it. */
@Composable
fun PrayerScreen(nav: HubNavigator) {
    HubPlaceholder(stringResource(R.string.hub_title_prayer), stringResource(R.string.hub_note_prayer)) { nav.back() }
}
