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
import dev.caraalink.hub.core.HubScreen
import dev.caraalink.hub.core.HubServices
import dev.caraalink.hub.core.HubSettings
import dev.caraalink.hub.ui.LocalHubClock
import dev.caraalink.hub.ui.LocalHubSettings
import dev.caraalink.hub.ui.phone.HubPhoneKeys
import dev.caraalink.hub.ui.theme.Hub
import dev.caraalink.hub.ui.theme.HubChip
import dev.caraalink.hub.ui.theme.HubGlass
import dev.caraalink.hub.ui.theme.HubIcons
import dev.caraalink.hub.ui.trips.BigValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.foundation.layout.height
import dev.caraalink.hub.ui.theme.HubDimens
import dev.caraalink.hub.ui.theme.hubClickable
import dev.caraalink.hub.ui.theme.localDigits
import dev.caraalink.hub.ui.trips.ScreenHeader
import dev.caraalink.hub.ui.trips.km
import dev.caraalink.hub.ui.trips.whole
import java.time.ZonedDateTime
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
    var style by remember { mutableStateOf(SpeedoStyle.of(prefs.getString(SpeedoStyle.PREF, null))) }
    val prayerDay by HubServices.prayer.today.collectAsState()
    val faceBrightness = GaugeNight.brightness(
        prayerDay, ZonedDateTime.now(clock), prefs.getFloat(GaugeNight.PREF, GaugeNight.DEFAULT),
    )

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
        ScreenHeader(null, onBack = { nav.back() }) {
            if (!drive.hasFix) Text(stringResource(R.string.hub_speedo_no_fix), style = Hub.type.body, color = c.warn)
        }
        Row(Modifier.fillMaxSize(), horizontalArrangement = Arrangement.spacedBy(HubDimens.Gap), verticalAlignment = Alignment.CenterVertically) {
            // RTL: the gauge on the reading side, the stat cards on the far side (prototype).
            Box(Modifier.weight(1f).fillMaxHeight().padding(bottom = 40.dp), contentAlignment = Alignment.Center) {
                // Tap the gauge to try the next style (PLAN 8 #12); the phone picks it too.
                Box(Modifier.hubClickable {
                    style = style.next()
                    prefs.edit().putString(SpeedoStyle.PREF, style.key).apply()
                }.testTag("speedo_gauge")) {
                    StyledSpeedGauge(style, drive.speedKmh, limit, 500.dp, intro = true, faceBrightness = faceBrightness)
                }
            }
            Column(Modifier.width(330.dp).padding(bottom = 40.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                Stat(HubIcons.Flag, Color(0xFF3B82F6), stringResource(R.string.hub_speedo_max), whole(drive.tripMaxKmh),
                    stringResource(R.string.hub_kmh_unit), "speedo_max")
                Stat(
                    HubIcons.Timer, Color(0xFF8B5CF6), stringResource(R.string.hub_speedo_best),
                    when {
                        running -> stringResource(R.string.hub_speedo_running)
                        best != null -> localDigits(String.format(Locale.US, "%.1f", best!! / 1000f))
                        else -> "—"
                    },
                    if (best != null && !running) stringResource(R.string.hub_speedo_sec_unit) else null, "speedo_best",
                    // FEATURES-v3 F7: the timer opens the performance screen with every run and its curve.
                    onClick = { nav.go(HubScreen.PERF) },
                )
                Stat(HubIcons.Route, Color(0xFF22C55E), stringResource(R.string.hub_speedo_trip), km(drive.tripKm),
                    stringResource(R.string.hub_km_unit), "speedo_trip")
                HubGlass(Modifier.fillMaxWidth().height(120.dp).testTag("speedo_limit"), radius = HubDimens.CardRadiusSmall) {
                    Column(Modifier.fillMaxSize().padding(horizontal = 20.dp, vertical = 12.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(stringResource(R.string.hub_speedo_limit), style = Hub.type.caption, color = c.label)
                        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                            LimitButton("−", "speedo_limit_minus") { setLimit(limit - 5) }
                            Box(Modifier.weight(1f).testTag("speedo_limit_value"), contentAlignment = Alignment.Center) {
                                BigValue(localDigits(limit.toString()), null, size = 38, hot = true)
                            }
                            LimitButton("+", "speedo_limit_plus") { setLimit(limit + 5) }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun Stat(icon: ImageVector, color: Color, label: String, value: String, unit: String?, tag: String, onClick: (() -> Unit)? = null) {
    HubGlass(Modifier.fillMaxWidth().height(120.dp).testTag(tag), onClick = onClick, radius = HubDimens.CardRadiusSmall) {
        Row(Modifier.fillMaxSize().padding(horizontal = 20.dp), verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            HubChip(icon, color, size = 48.dp)
            Column(Modifier.weight(1f)) {
                Text(label, style = Hub.type.caption, color = Hub.colors.label)
                BigValue(value, unit, size = 36)
            }
        }
    }
}

@Composable
private fun LimitButton(text: String, tag: String, onClick: () -> Unit) {
    HubGlass(Modifier.size(52.dp).testTag(tag), onClick = onClick, radius = 16.dp, contentAlignment = Alignment.Center) {
        Text(text, style = Hub.type.title, color = Hub.colors.textStrong)
    }
}
