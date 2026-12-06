package dev.caraalink.hub.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import dev.caraalink.hub.calc.DayCycle
import dev.caraalink.hub.core.HubServices
import dev.caraalink.hub.core.HubSettings
import dev.caraalink.hub.ui.theme.HubColors
import dev.caraalink.hub.ui.theme.HubThemes
import dev.caraalink.hub.ui.theme.atNight
import kotlinx.coroutines.delay
import java.time.Clock
import java.time.ZonedDateTime

/** How the car screen looks right now (FEATURES-v3 F1): day or night, Ramadan or not, and the colours that follow. */
@Immutable
data class DayLook(val phase: DayCycle.Phase, val ramadan: Boolean, val colors: HubColors) {
    val night: Boolean get() = phase == DayCycle.Phase.NIGHT

    companion object {
        fun of(settings: HubSettings.Values, now: ZonedDateTime, day: dev.caraalink.hub.core.PrayerDay?): DayLook {
            val phase = DayCycle.phase(now, day, settings.themeMode)
            val ramadan = settings.ramadanTheme && DayCycle.ramadanDay(now, day, settings.hijriOffsetDays) != null
            val base = if (ramadan) HubThemes.Ramadan else HubThemes.byIndex(settings.theme)
            return DayLook(phase, ramadan, if (phase == DayCycle.Phase.NIGHT) base.atNight() else base)
        }
    }
}

/** How often the look is re-checked; sunrise and Maghrib only need minute accuracy. */
private const val LOOK_CHECK_MS = 30_000L

/**
 * The current [DayLook], re-checked every 30 s while [ticking] (never in screenshot tests).
 * Its own state, so the whole Hub recomposes only when the look really changes.
 */
@Composable
fun rememberDayLook(settings: HubSettings.Values, clock: Clock, ticking: Boolean): DayLook {
    val day by HubServices.prayer.today.collectAsState()
    var now by remember(clock) { mutableStateOf(ZonedDateTime.now(clock)) }
    if (ticking) {
        LaunchedEffect(clock) {
            while (true) {
                delay(LOOK_CHECK_MS)
                now = ZonedDateTime.now(clock)
            }
        }
    }
    return remember(settings, day, now.toLocalDate(), now.hour, now.minute) { DayLook.of(settings, now, day) }
}
