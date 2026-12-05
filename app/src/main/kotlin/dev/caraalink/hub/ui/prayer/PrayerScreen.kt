package dev.caraalink.hub.ui.prayer

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.preference.PreferenceManager
import dev.caraalink.R
import dev.caraalink.hub.calc.PrayerCalc
import dev.caraalink.hub.core.HubNavigator
import dev.caraalink.hub.core.HubServices
import dev.caraalink.hub.core.HubSettings
import dev.caraalink.hub.core.PrayerTime
import dev.caraalink.hub.ui.LocalHubSettings
import dev.caraalink.hub.ui.theme.tightLine
import dev.caraalink.hub.ui.rememberHubNow
import dev.caraalink.hub.ui.theme.BackButton
import dev.caraalink.hub.ui.theme.Hub
import dev.caraalink.hub.ui.theme.HubThemes
import dev.caraalink.hub.ui.theme.CompassDial
import dev.caraalink.hub.ui.theme.HubChip
import dev.caraalink.hub.ui.theme.HubDimens
import dev.caraalink.hub.ui.theme.HubGlass
import dev.caraalink.hub.ui.theme.HubIcons
import dev.caraalink.hub.ui.theme.glass
import dev.caraalink.hub.ui.theme.localDigits
import dev.caraalink.hub.ui.theme.numerals
import java.time.format.DateTimeFormatter
import java.util.Locale
import java.time.ZonedDateTime

/** Today's five prayers (next one highlighted, with time left), the adhan switch and the qibla. */
@Composable
fun PrayerScreen(nav: HubNavigator) {
    val today by HubServices.prayer.today.collectAsState()
    val next by HubServices.prayer.next.collectAsState()
    val weather by HubServices.weather.weather.collectAsState()
    val drive by HubServices.drive.state.collectAsState()
    val now = rememberHubNow()
    val c = Hub.colors

    Column(Modifier.fillMaxSize().padding(horizontal = 30.dp, vertical = 22.dp).testTag("hub_prayer"), verticalArrangement = Arrangement.spacedBy(22.dp)) {
        Row(verticalAlignment = Alignment.Top) {
            Column(Modifier.weight(1f)) {
                Text(stringResource(R.string.hub_title_prayer), style = Hub.type.title, color = c.textStrong)
                Text(
                    listOfNotNull(weather?.city, stringResource(R.string.hub_prayer_screen_note)).joinToString(" • "),
                    style = Hub.type.label.copy(fontWeight = FontWeight.Normal), color = c.label,
                )
            }
            BackButton({ nav.back() })
        }
        val five = today?.times.orEmpty().filter { it.name in PrayerCalc.FIVE }
        Row(Modifier.fillMaxWidth().height(208.dp), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            five.forEach { p ->
                val isNext = next?.let { it.name == p.name && it.at.toLocalDate() == p.at.toLocalDate() } == true
                PrayerCard(p, isNext, now, Modifier.weight(1f).fillMaxHeight())
            }
        }
        Row(Modifier.fillMaxWidth().weight(1f), horizontalArrangement = Arrangement.spacedBy(20.dp)) {
            HubGlass(Modifier.weight(1.1f).fillMaxHeight().testTag("prayer_qibla")) {
                Row(Modifier.fillMaxSize().padding(horizontal = 36.dp), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(stringResource(R.string.hub_qibla), style = Hub.type.title, color = c.textStrong)
                        today?.let {
                            Text(qiblaLine(it.qiblaDeg), style = Hub.type.body.copy(fontWeight = FontWeight.Normal), color = c.label)
                            val place = drive.lat?.takeIf { drive.hasFix }?.let { lat -> lat to drive.lon!! } ?: (30.0444 to 31.2357)
                            Text(makkahLine(place.first, place.second), style = Hub.type.label.copy(fontWeight = FontWeight.Normal), color = c.warn)
                        }
                    }
                    today?.let { CompassDial(it.qiblaDeg, 200.dp) }
                }
            }
            AdhanCard(Modifier.weight(1f).fillMaxHeight())
        }
    }
}

@Composable
private fun PrayerCard(p: PrayerTime, isNext: Boolean, now: ZonedDateTime, modifier: Modifier) {
    val c = Hub.colors
    HubGlass(
        modifier.testTag(if (isNext) "prayer_next" else "prayer_${p.name.name.lowercase()}"),
        hot = if (isNext) c.accent2 else null,
        radius = HubDimens.CardRadiusSmall,
        contentAlignment = Alignment.Center,
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(14.dp)) {
            Text(prayerLabel(p.name), style = Hub.type.heading.copy(fontWeight = if (isNext) FontWeight.ExtraBold else FontWeight.Normal),
                color = if (isNext) Color.White else c.subtle)
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(localDigits(p.at.format(DateTimeFormatter.ofPattern("h:mm", Locale.US))),
                    style = Hub.type.number.copy(fontSize = 52.sp).numerals(), modifier = Modifier.tightLine(58.dp))
                Text(stringResource(if (p.at.hour < 12) R.string.hub_am else R.string.hub_pm), style = Hub.type.label, color = c.label)
            }
            if (isNext) {
                Text(stringResource(R.string.hub_left) + " " + countdownWords(now, p.at), style = Hub.type.label.copy(fontWeight = FontWeight.Bold), color = c.go)
            }
        }
    }
}

/** Switches `adhan_enabled`; the live prayer module reads it each time a prayer comes. */
@Composable
private fun AdhanCard(modifier: Modifier) {
    val c = Hub.colors
    val ctx = LocalContext.current
    val initial = LocalHubSettings.current.adhanEnabled
    var on by remember { mutableStateOf(initial) }
    val state = stringResource(if (on) R.string.hub_on else R.string.hub_off)
    HubGlass(
        modifier.testTag("adhan_toggle").semantics { stateDescription = state; contentDescription = state },
        onClick = {
            on = !on
            PreferenceManager.getDefaultSharedPreferences(ctx).edit().putBoolean(HubSettings.ADHAN_ENABLED, on).apply()
        },
        contentAlignment = Alignment.Center,
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(14.dp)) {
            HubChip(HubIcons.Bell, if (on) HubThemes.TilePrayer else Color(0xFF3A4652), size = 60.dp)
            Text(stringResource(if (on) R.string.hub_adhan_on else R.string.hub_adhan_off), style = Hub.type.heading.copy(fontWeight = FontWeight.ExtraBold), color = c.textStrong)
            Switch(on)
            Text(stringResource(R.string.hub_adhan_note), style = Hub.type.label.copy(fontWeight = FontWeight.Normal), color = c.label)
        }
    }
}

@Composable
private fun Switch(on: Boolean) {
    val c = Hub.colors
    Box(
        Modifier.size(width = 84.dp, height = 44.dp)
            .glass(hot = if (on) HubThemes.TilePrayer else null, radius = 22.dp),
        contentAlignment = if (on) Alignment.CenterEnd else Alignment.CenterStart,
    ) { Box(Modifier.padding(5.dp).size(34.dp).clip(CircleShape).background(if (on) Color.White else c.subtle)) }
}
