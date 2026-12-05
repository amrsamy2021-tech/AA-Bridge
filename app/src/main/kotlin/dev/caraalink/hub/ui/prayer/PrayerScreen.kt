package dev.caraalink.hub.ui.prayer

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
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
import androidx.compose.ui.graphics.Brush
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
import dev.caraalink.hub.ui.rememberHubNow
import dev.caraalink.hub.ui.theme.BackButton
import dev.caraalink.hub.ui.theme.Hub
import dev.caraalink.hub.ui.theme.HubCard
import dev.caraalink.hub.ui.theme.HubThemes
import java.time.ZonedDateTime

/** Today's five prayers (next one highlighted, with time left), the adhan switch and the qibla. */
@Composable
fun PrayerScreen(nav: HubNavigator) {
    val today by HubServices.prayer.today.collectAsState()
    val next by HubServices.prayer.next.collectAsState()
    val weather by HubServices.weather.weather.collectAsState()
    val now = rememberHubNow()
    val c = Hub.colors

    Column(Modifier.fillMaxSize().padding(22.dp).testTag("hub_prayer"), verticalArrangement = Arrangement.spacedBy(18.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            BackButton({ nav.back() })
            Spacer(Modifier.width(18.dp))
            val title = stringResource(R.string.hub_title_prayer) + (weather?.city?.let { " • $it" } ?: "")
            Text(title, style = Hub.type.title, color = c.textStrong)
            Spacer(Modifier.weight(1f))
            Text(stringResource(R.string.hub_prayer_screen_note), style = Hub.type.label.copy(fontWeight = FontWeight.Normal), color = c.muted)
        }
        val five = today?.times.orEmpty().filter { it.name in PrayerCalc.FIVE }
        Row(Modifier.fillMaxWidth().height(230.dp), horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            five.forEach { p ->
                val isNext = next?.let { it.name == p.name && it.at.toLocalDate() == p.at.toLocalDate() } == true
                PrayerCard(p, isNext, now, Modifier.weight(1f).fillMaxHeight())
            }
        }
        Row(Modifier.fillMaxWidth().weight(1f), horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            AdhanCard(Modifier.weight(1f).fillMaxHeight())
            HubCard(Modifier.weight(1f).fillMaxHeight().testTag("prayer_qibla")) {
                Row(Modifier.fillMaxSize().padding(horizontal = 34.dp), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(stringResource(R.string.hub_qibla), style = Hub.type.title, color = c.textStrong)
                        today?.let { Text(qiblaLine(it.qiblaDeg), style = Hub.type.body.copy(fontWeight = FontWeight.Normal), color = c.subtle) }
                    }
                    today?.let { QiblaCompass(it.qiblaDeg, 210.dp) }
                }
            }
        }
    }
}

@Composable
private fun PrayerCard(p: PrayerTime, isNext: Boolean, now: ZonedDateTime, modifier: Modifier) {
    val c = Hub.colors
    val teal = HubThemes.TilePrayer
    HubCard(
        modifier.testTag(if (isNext) "prayer_next" else "prayer_${p.name.name.lowercase()}"),
        background = if (isNext) teal else null,
        borderColor = if (isNext) teal.copy(alpha = 0.9f) else null,
        contentAlignment = Alignment.Center,
    ) {
        if (isNext) Box(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(Color.White.copy(alpha = 0.10f), Color.Transparent))))
        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(prayerLabel(p.name), style = Hub.type.heading.copy(fontWeight = if (isNext) FontWeight.ExtraBold else FontWeight.SemiBold),
                color = if (isNext) Color.White else c.subtle)
            Text(prayerClock(p.at), style = Hub.type.title, color = if (isNext) Color.White else c.textStrong)
            if (isNext) {
                Text(stringResource(R.string.hub_left) + " " + countdown(now, p.at), style = Hub.type.label, color = Color.White.copy(alpha = 0.85f))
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
    HubCard(
        modifier.testTag("adhan_toggle").semantics { stateDescription = state; contentDescription = state },
        onClick = {
            on = !on
            PreferenceManager.getDefaultSharedPreferences(ctx).edit().putBoolean(HubSettings.ADHAN_ENABLED, on).apply()
        },
        borderColor = if (on) c.accent1.copy(alpha = 0.6f) else null,
        contentAlignment = Alignment.Center,
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text("🔔 " + stringResource(R.string.hub_adhan_title), style = Hub.type.title.copy(fontSize = 32.sp), color = c.textStrong)
            Text(stringResource(R.string.hub_adhan_note), style = Hub.type.body.copy(fontWeight = FontWeight.Normal), color = c.subtle)
            Switch(on)
        }
    }
}

@Composable
private fun Switch(on: Boolean) {
    val c = Hub.colors
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Box(
            Modifier.size(width = 74.dp, height = 40.dp).clip(RoundedCornerShape(20.dp))
                .background(if (on) c.accent1 else c.track),
            contentAlignment = if (on) Alignment.CenterEnd else Alignment.CenterStart,
        ) { Box(Modifier.padding(4.dp).size(32.dp).clip(CircleShape).background(Color.White)) }
        Text(stringResource(if (on) R.string.hub_on else R.string.hub_off), style = Hub.type.label,
            color = if (on) c.accent1 else c.muted)
    }
}

