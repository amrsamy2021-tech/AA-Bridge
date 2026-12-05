package dev.caraalink.hub.ui.speedo

import androidx.preference.PreferenceManager
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import dev.caraalink.R
import dev.caraalink.hub.core.HubNavigator
import dev.caraalink.hub.core.HubServices
import dev.caraalink.hub.core.HubSettings
import dev.caraalink.hub.ui.LocalHubClock
import dev.caraalink.hub.ui.LocalHubSettings
import dev.caraalink.hub.ui.phone.HubPhoneKeys
import dev.caraalink.hub.ui.theme.Hub
import dev.caraalink.hub.ui.theme.HubCard
import dev.caraalink.hub.ui.theme.HubDimens
import dev.caraalink.hub.ui.theme.SpeedGauge
import dev.caraalink.hub.ui.theme.localDigits
import dev.caraalink.hub.ui.trips.ScreenHeader
import dev.caraalink.hub.ui.trips.duration
import dev.caraalink.hub.ui.trips.km
import dev.caraalink.hub.ui.trips.whole
import java.util.Locale

/** Big GPS speedometer: top speed, speed-limit alert with +/-, best 0-100 time, this drive's numbers. */
@Composable
fun SpeedoScreen(nav: HubNavigator) {
    val c = Hub.colors
    val context = LocalContext.current
    val prefs = remember(context) { PreferenceManager.getDefaultSharedPreferences(context) }
    val drive by HubServices.drive.state.collectAsState()
    val clock = LocalHubClock.current
    val startLimit = LocalHubSettings.current.speedLimitKmh
    var limit by remember { mutableIntStateOf(startLimit) }
    var best by remember { mutableStateOf(prefs.getLong(HubPhoneKeys.BEST_0_100_MS, 0L).takeIf { it > 0 }) }
    val timer = remember { ZeroToHundred() }
    var running by remember { mutableStateOf(false) }

    LaunchedEffect(drive.speedKmh) {
        timer.feed(drive.speedKmh, clock.millis())?.let { ms ->
            best = ZeroToHundred.better(best, ms)
            prefs.edit().putLong(HubPhoneKeys.BEST_0_100_MS, best!!).apply()
        }
        running = timer.running
    }

    fun setLimit(v: Int) {
        limit = v.coerceIn(20, 220)
        prefs.edit().putString(HubSettings.SPEED_LIMIT_KMH, limit.toString()).apply()
    }

    Column(Modifier.fillMaxSize().padding(HubDimens.ScreenPadding).testTag("hub_speedo")) {
        ScreenHeader(stringResource(R.string.hub_title_speedo), onBack = { nav.back() }) {
            if (!drive.hasFix) Text(stringResource(R.string.hub_speedo_no_fix), style = Hub.type.body, color = c.warn)
        }
        Row(Modifier.fillMaxSize().padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(HubDimens.Gap)) {
            Box(Modifier.weight(1f).fillMaxHeight(), contentAlignment = Alignment.Center) {
                SpeedGauge(drive.speedKmh, limit, 560.dp)
            }
            Column(Modifier.width(380.dp).fillMaxHeight(), verticalArrangement = Arrangement.spacedBy(HubDimens.Gap)) {
                Stat(stringResource(R.string.hub_speedo_max), stringResource(R.string.hub_kmh_value, whole(drive.tripMaxKmh)), "speedo_max")
                HubCard(Modifier.fillMaxWidth().weight(1f).testTag("speedo_limit")) {
                    Column(Modifier.padding(horizontal = 22.dp, vertical = 14.dp)) {
                        Text(stringResource(R.string.hub_speedo_limit), style = Hub.type.label, color = c.muted)
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            LimitButton("−", "speedo_limit_minus") { setLimit(limit - 5) }
                            Text(localDigits(limit.toString()), style = Hub.type.display, color = c.hot,
                                modifier = Modifier.weight(1f).testTag("speedo_limit_value"),
                                textAlign = androidx.compose.ui.text.style.TextAlign.Center)
                            LimitButton("+", "speedo_limit_plus") { setLimit(limit + 5) }
                        }
                    }
                }
                Stat(
                    stringResource(R.string.hub_speedo_best),
                    if (running) stringResource(R.string.hub_speedo_running)
                    else best?.let { stringResource(R.string.hub_speedo_seconds, localDigits(String.format(Locale.US, "%.1f", it / 1000f))) } ?: "—",
                    "speedo_best",
                )
                Stat(stringResource(R.string.hub_speedo_trip),
                    stringResource(R.string.hub_km_value, km(drive.tripKm)) + " • " + duration(drive.tripMinutes.toLong()), "speedo_trip")
            }
        }
    }
}

@Composable
private fun androidx.compose.foundation.layout.ColumnScope.Stat(label: String, value: String, tag: String) {
    HubCard(Modifier.fillMaxWidth().weight(1f).testTag(tag)) {
        Column(Modifier.padding(horizontal = 22.dp, vertical = 12.dp)) {
            Text(label, style = Hub.type.label, color = Hub.colors.muted)
            Text(value, style = Hub.type.heading, color = Hub.colors.textStrong, maxLines = 1)
        }
    }
}

@Composable
private fun LimitButton(text: String, tag: String, onClick: () -> Unit) {
    HubCard(Modifier.size(HubDimens.MinTouch).testTag(tag), onClick = onClick, contentAlignment = Alignment.Center) {
        Text(text, style = Hub.type.title, color = Hub.colors.textStrong)
    }
}
