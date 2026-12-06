package dev.caraalink.hub.ui.prayer

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.DisposableEffect
import androidx.compose.ui.graphics.Brush
import dev.caraalink.hub.calc.AdhanPrefs
import dev.caraalink.hub.ui.theme.HubIcon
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
            // Adhkar (FEATURES-v3 F2), one tap away from the prayer times.
            if (LocalHubSettings.current.adhkarOn) {
                dev.caraalink.hub.ui.theme.Pill(
                    onClick = { nav.go(dev.caraalink.hub.core.HubScreen.ADHKAR) },
                    modifier = Modifier.padding(end = 16.dp).testTag("prayer_adhkar"),
                ) {
                    HubIcon(HubIcons.Sun, tint = c.accent2, size = 24.dp)
                    Text(stringResource(R.string.hub_adhkar_button), style = Hub.type.body, color = c.textStrong)
                }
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

/**
 * The adhan card (PLAN §8 rows 9 and 10): the master switch (`adhan_enabled`), one row per prayer with its
 * voice (Refaat / Menshawy / tone / none) and a ▶ preview, and the Sha'rawi dua toggle.
 */
@Composable
private fun AdhanCard(modifier: Modifier) {
    val c = Hub.colors
    val ctx = LocalContext.current
    val prefs = remember { PreferenceManager.getDefaultSharedPreferences(ctx) }
    var on by remember { mutableStateOf(HubSettings.read(prefs).adhanEnabled) }
    var adhan by remember { mutableStateOf(AdhanPrefs.read(prefs)) }
    val previewing by AdhanPlayer.previewing.collectAsState()
    DisposableEffect(Unit) { onDispose { if (AdhanPlayer.previewing.value != null) AdhanPlayer.stop() } }
    val onState = stringResource(if (on) R.string.hub_on else R.string.hub_off)
    HubGlass(modifier.testTag("adhan_card")) {
        Column(Modifier.fillMaxSize().padding(horizontal = 20.dp, vertical = 14.dp), verticalArrangement = Arrangement.SpaceBetween) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                HubChip(HubIcons.Bell, if (on) HubThemes.TilePrayer else Color(0xFF3A4652), size = 36.dp)
                Text(stringResource(R.string.hub_adhan), style = Hub.type.heading.copy(fontWeight = FontWeight.ExtraBold), color = c.textStrong)
                Text(stringResource(R.string.hub_adhan_pick_note), style = Hub.type.label.copy(fontWeight = FontWeight.Normal), color = c.label,
                    modifier = Modifier.weight(1f), maxLines = 1)
                Box(
                    Modifier.testTag("adhan_toggle").semantics { stateDescription = onState; contentDescription = onState }
                        .clickable {
                            on = !on
                            prefs.edit().putBoolean(HubSettings.ADHAN_ENABLED, on).apply()
                        },
                ) { Switch(on, small = true) }
            }
            AdhanPrefs.PRAYERS.forEach { p ->
                val voice = adhan.voice(p)
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(prayerLabel(p), style = Hub.type.label.copy(fontWeight = FontWeight.Bold, fontSize = 17.sp), color = c.textStrong,
                        modifier = Modifier.width(64.dp))
                    VoicePicker(voice, Modifier.weight(1f).testTag("adhan_${p.name.lowercase()}")) { v ->
                        prefs.edit().putString(AdhanPrefs.key(p), v.key).apply()
                        adhan = AdhanPrefs.read(prefs)
                    }
                    val playingThis = previewing != null && previewing == voice
                    Box(
                        Modifier.size(38.dp).clip(CircleShape).background(Color.White.copy(alpha = 0.08f))
                            .testTag("adhan_preview_${p.name.lowercase()}")
                            .clickable(enabled = voice != AdhanPrefs.Voice.OFF) { AdhanPlayer.preview(ctx, voice) },
                        contentAlignment = Alignment.Center,
                    ) {
                        HubIcon(if (playingThis) HubIcons.Stop else HubIcons.Triangle,
                            tint = if (voice == AdhanPrefs.Voice.OFF) c.label else Color.White, size = 18.dp)
                    }
                }
            }
            Row(Modifier.fillMaxWidth().testTag("adhan_dua").clickable {
                    prefs.edit().putBoolean(AdhanPrefs.DUA_AFTER, !adhan.duaAfter).apply()
                    adhan = AdhanPrefs.read(prefs)
                },
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(stringResource(R.string.hub_adhan_dua_after), style = Hub.type.label.copy(fontWeight = FontWeight.Bold, fontSize = 17.sp),
                    color = c.textStrong, modifier = Modifier.weight(1f))
                Switch(adhan.duaAfter, small = true)
            }
        }
    }
}

/** Refaat | Menshawy | tone | none, as one glass track with the chosen voice lit. */
@Composable
private fun VoicePicker(selected: AdhanPrefs.Voice, modifier: Modifier, onPick: (AdhanPrefs.Voice) -> Unit) {
    val c = Hub.colors
    val labels = mapOf(
        AdhanPrefs.Voice.REFAAT to R.string.hub_adhan_refaat,
        AdhanPrefs.Voice.MENSHAWY to R.string.hub_adhan_menshawy,
        AdhanPrefs.Voice.BEEP to R.string.hub_adhan_beep,
        AdhanPrefs.Voice.OFF to R.string.hub_adhan_none,
    )
    Row(modifier.height(40.dp).clip(RoundedCornerShape(20.dp)).background(Color.White.copy(alpha = 0.05f)).padding(3.dp)) {
        AdhanPrefs.Voice.entries.forEach { v ->
            val sel = v == selected
            val label = stringResource(labels.getValue(v))
            Box(
                Modifier.weight(1f).fillMaxHeight().clip(RoundedCornerShape(17.dp))
                    .then(if (sel) Modifier.background(Brush.verticalGradient(listOf(Color(0xFF1FC7B4), Color(0xFF0E8F84)))) else Modifier)
                    .semantics { contentDescription = label; if (sel) stateDescription = "selected" }
                    .clickable { onPick(v) },
                contentAlignment = Alignment.Center,
            ) {
                Text(label, style = Hub.type.label.copy(fontWeight = if (sel) FontWeight.ExtraBold else FontWeight.Normal, fontSize = 14.sp),
                    color = if (sel) Color.White else c.label, maxLines = 1)
            }
        }
    }
}

@Composable
private fun Switch(on: Boolean, small: Boolean = false) {
    val c = Hub.colors
    val h = if (small) 30.dp else 44.dp
    Box(
        Modifier.size(width = h * 1.9f, height = h)
            .glass(hot = if (on) HubThemes.TilePrayer else null, radius = h / 2),
        contentAlignment = if (on) Alignment.CenterEnd else Alignment.CenterStart,
    ) { Box(Modifier.padding(4.dp).size(h - 8.dp).clip(CircleShape).background(if (on) Color.White else c.subtle)) }
}
