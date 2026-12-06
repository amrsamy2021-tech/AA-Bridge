package dev.caraalink.hub.ui.welcome

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import dev.caraalink.R
import dev.caraalink.hub.calc.Adhkar
import dev.caraalink.hub.calc.DayCycle
import dev.caraalink.hub.calc.UsualTrip
import dev.caraalink.hub.core.HubNavigator
import dev.caraalink.hub.core.HubScreen
import dev.caraalink.hub.core.HubServices
import dev.caraalink.hub.ui.LocalHubSettings
import dev.caraalink.hub.ui.home.weatherText
import dev.caraalink.hub.ui.prayer.countdownWords
import dev.caraalink.hub.ui.prayer.prayerClock
import dev.caraalink.hub.ui.prayer.prayerLabel
import dev.caraalink.hub.ui.rememberHubNow
import dev.caraalink.hub.ui.theme.Hub
import dev.caraalink.hub.ui.theme.HubDimens
import dev.caraalink.hub.ui.theme.HubGlass
import dev.caraalink.hub.ui.theme.HubIcon
import dev.caraalink.hub.ui.theme.HubIcons
import dev.caraalink.hub.ui.theme.localDigits

private val CHIP_WIDTH = 300.dp
private val CHIP_HEIGHT = 78.dp

/**
 * Smart Welcome (FEATURES-v3 F3): small glass cards in the two top corners, around the logo. Start side:
 * weather and the next prayer (iftar / suhoor in Ramadan). End side: the usual trip learned from the saved
 * trips, and the adhkar of the hour (tap opens them). Each card hides when it has nothing to say.
 */
@Composable
fun BoxScope.WelcomeInfo(nav: HubNavigator, modifier: Modifier = Modifier) {
    val settings = LocalHubSettings.current
    val weather by HubServices.weather.weather.collectAsState()
    val today by HubServices.prayer.today.collectAsState()
    val next by HubServices.prayer.next.collectAsState()
    val trips by HubServices.trips.trips.collectAsState(initial = emptyList())
    val now = rememberHubNow()
    val c = Hub.colors

    val usual = remember(trips, now.hour, now.dayOfWeek) { UsualTrip.guess(trips, now) }
    val ramadan = DayCycle.ramadanCue(now, today, settings.hijriOffsetDays).takeIf { settings.ramadanTheme }
    val adhkar = Adhkar.sessionAt(now, today).takeIf { settings.adhkarOn }

    Column(
        modifier.align(Alignment.TopStart).padding(HubDimens.ScreenPadding).testTag("welcome_info_start"),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        weather?.let { w ->
            InfoChip(
                weatherIcon(w.code), stringResource(R.string.hub_wi_weather),
                localDigits("${w.tempC}°") + "  " + weatherText(w.code), tag = "welcome_info_weather",
            )
        }
        when (ramadan) {
            is DayCycle.RamadanCue.Iftar -> InfoChip(
                HubIcons.Moon, localDigits(stringResource(R.string.hub_wi_ramadan_day, ramadan.day.toString())),
                stringResource(R.string.hub_wi_iftar_in, countdownWords(now, ramadan.at)), hot = c.warn, tag = "welcome_info_ramadan",
            )
            is DayCycle.RamadanCue.Suhoor -> InfoChip(
                HubIcons.Moon, localDigits(stringResource(R.string.hub_wi_ramadan_day, ramadan.day.toString())),
                stringResource(R.string.hub_wi_suhoor, ramadan.fajr?.let { prayerClock(it) }.orEmpty()), hot = c.warn,
                tag = "welcome_info_ramadan",
            )
            null -> next?.let { p ->
                InfoChip(
                    HubIcons.Mosque, stringResource(R.string.hub_wi_next_prayer),
                    "${prayerLabel(p.name)} ${prayerClock(p.at)}", tag = "welcome_info_prayer",
                )
            }
        }
    }

    Column(
        modifier.align(Alignment.TopEnd).padding(HubDimens.ScreenPadding).testTag("welcome_info_end"),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        horizontalAlignment = Alignment.End,
    ) {
        usual?.let { u ->
            val place = u.label ?: stringResource(
                when (u.place) {
                    UsualTrip.Place.HOME -> R.string.hub_wi_home
                    UsualTrip.Place.WORK -> R.string.hub_wi_work
                    UsualTrip.Place.OTHER -> R.string.hub_wi_other
                },
            )
            InfoChip(
                HubIcons.Route, stringResource(R.string.hub_wi_usual),
                place + " • " + localDigits(stringResource(R.string.hub_wi_usual_time, u.typicalMinutes.toString())),
                tag = "welcome_info_usual",
            )
        }
        adhkar?.let { s ->
            InfoChip(
                HubIcons.Sun, stringResource(R.string.hub_adhkar_button),
                stringResource(if (s == Adhkar.Session.MORNING) R.string.hub_adhkar_morning else R.string.hub_adhkar_evening),
                hot = c.accent2, tag = "welcome_info_adhkar",
            ) { nav.go(HubScreen.ADHKAR) }
        }
    }
}

@Composable
private fun InfoChip(
    icon: ImageVector,
    label: String,
    value: String,
    tag: String,
    hot: Color? = null,
    onClick: (() -> Unit)? = null,
) {
    val c = Hub.colors
    HubGlass(
        Modifier.width(CHIP_WIDTH).height(CHIP_HEIGHT).testTag(tag),
        onClick = onClick, hot = hot, radius = HubDimens.CardRadiusSmall,
    ) {
        Row(
            Modifier.fillMaxSize().padding(horizontal = 16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            HubIcon(icon, tint = c.accent2, size = 44.dp)
            Column(Modifier.weight(1f)) {
                Text(label, style = Hub.type.caption, color = c.label, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(
                    value, style = Hub.type.body.copy(fontWeight = FontWeight.Bold), color = c.textStrong,
                    maxLines = 1, overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

private fun weatherIcon(code: Int): ImageVector = when (code) {
    0 -> HubIcons.Sun
    1, 2 -> HubIcons.PartlyCloudy
    in 51..67, in 80..82, in 95..99 -> HubIcons.Rain
    else -> HubIcons.Cloud
}
