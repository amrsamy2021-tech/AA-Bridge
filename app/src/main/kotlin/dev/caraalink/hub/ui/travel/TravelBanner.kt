package dev.caraalink.hub.ui.travel

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import dev.caraalink.R
import dev.caraalink.hub.core.HubNavigator
import dev.caraalink.hub.core.HubScreen
import dev.caraalink.hub.travel.TravelState
import dev.caraalink.hub.ui.LocalHubTicks
import dev.caraalink.hub.ui.theme.Hub
import dev.caraalink.hub.ui.theme.HubIcon
import dev.caraalink.hub.ui.theme.HubIcons
import dev.caraalink.hub.ui.theme.Pill
import kotlinx.coroutines.delay

/**
 * When Google Maps starts a long trip, travel mode turns on by itself: this pill says so for a few
 * seconds over any screen except travel itself, and opens it on tap. Touches elsewhere pass through.
 */
@Composable
fun TravelAutoStartBanner(nav: HubNavigator, current: HubScreen) {
    val source = rememberTravelSource()
    val state by source.state.collectAsState()
    val view = (state as? TravelState.Active)?.view?.takeIf { it.autoStarted }
    var visible by remember { mutableStateOf(false) }
    val ticks = LocalHubTicks.current
    // Once per auto-started trip: shown when it starts, hidden after a few seconds or when the trip ends.
    LaunchedEffect(view != null) {
        visible = view != null
        if (visible && ticks) { delay(SHOW_MS); visible = false }
    }
    Box(Modifier.fillMaxWidth().padding(top = 18.dp), contentAlignment = Alignment.TopCenter) {
        AnimatedVisibility(
            visible = visible && view != null && current != HubScreen.TRAVEL,
            enter = fadeIn() + slideInVertically { -it }, exit = fadeOut() + slideOutVertically { -it },
        ) {
            Pill(Modifier.testTag("travel_banner"), accent = Hub.colors.accent1, onClick = { visible = false; nav.go(HubScreen.TRAVEL) }) {
                Row(Modifier.padding(horizontal = 22.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                    HubIcon(HubIcons.Route, tint = Hub.colors.accent1, size = 24.dp)
                    Text(
                        "  " + stringResource(R.string.hub_tr_banner, TravelFormat.km(view?.remainingKm ?: 0.0)),
                        style = Hub.type.body, color = Hub.colors.textStrong,
                    )
                }
            }
        }
    }
}

private const val SHOW_MS = 12_000L
