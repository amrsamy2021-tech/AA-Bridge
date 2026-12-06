package dev.caraalink.hub.ui

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.Density
import dev.caraalink.hub.core.HubBackStack
import dev.caraalink.hub.core.HubNavigator
import dev.caraalink.hub.core.HubScreen
import dev.caraalink.hub.core.HubServices
import dev.caraalink.hub.core.HubSettings
import androidx.compose.foundation.background
import androidx.compose.ui.graphics.Color
import dev.caraalink.hub.ui.adhkar.AdhkarScreen
import androidx.annotation.StringRes
import androidx.compose.ui.res.stringResource
import dev.caraalink.R
import dev.caraalink.hub.ui.eq.EqSheetHost
import dev.caraalink.hub.ui.theme.HubPlaceholder
import dev.caraalink.hub.ui.fuel.FuelScreen
import dev.caraalink.hub.ui.guest.GuestGate
import dev.caraalink.hub.ui.messages.MessageBanner
import dev.caraalink.hub.ui.messages.MessagesScreen
import dev.caraalink.hub.ui.voice.VoiceScreen
import dev.caraalink.hub.ui.home.HomeScreen
import dev.caraalink.hub.ui.maint.MaintScreen
import dev.caraalink.hub.ui.parked.ParkedScreen
import dev.caraalink.hub.ui.prayer.PrayerScreen
import dev.caraalink.hub.ui.speedo.SpeedoScreen
import dev.caraalink.hub.ui.theme.HubBackground
import dev.caraalink.hub.ui.theme.HubTheme
import dev.caraalink.hub.ui.speedo.OverSpeedWarning
import dev.caraalink.hub.ui.road.RoadAlertHost
import dev.caraalink.hub.ui.road.rememberSpeedLimitKmh
import dev.caraalink.hub.ui.speedo.warmGaugeFaces
import androidx.compose.animation.core.tween
import androidx.compose.runtime.LaunchedEffect
import dev.caraalink.hub.ui.theme.hubCanvasScale
import dev.caraalink.hub.ui.travel.TravelAutoStartBanner
import dev.caraalink.hub.ui.travel.TravelScreen
import dev.caraalink.hub.ui.trips.TripsScreen
import dev.caraalink.hub.ui.video.VideoScreen
import dev.caraalink.hub.ui.waiting.WaitingScreen
import dev.caraalink.hub.ui.welcome.WelcomeScreen
import kotlinx.coroutines.delay
import java.time.Clock
import java.time.ZonedDateTime

/** The clock every car screen shows. Tests and screenshots pass a fixed one. */
val LocalHubClock = staticCompositionLocalOf<Clock> { Clock.systemDefaultZone() }

/** False in screenshot tests: [rememberHubNow] then never ticks, so a frame never waits on a timer. */
val LocalHubTicks = staticCompositionLocalOf { true }

/** The current time from [LocalHubClock], refreshed on every whole second while [LocalHubTicks]. */
@Composable
fun rememberHubNow(): ZonedDateTime {
    val clock = LocalHubClock.current
    val ticks = LocalHubTicks.current
    var now by remember(clock) { mutableStateOf(ZonedDateTime.now(clock)) }
    if (ticks) {
        LaunchedEffect(clock) {
            while (true) {
                delay(1_000 - clock.millis() % 1_000)
                now = ZonedDateTime.now(clock)
            }
        }
    }
    return now
}

/** The user's Hub settings, read once per show of the Hub. */
val LocalHubSettings = staticCompositionLocalOf { HubSettings.Values() }

/**
 * Everything the car sees while the Hub is up. Routes [nav]'s current screen to the screen entry point
 * in each workstream's package; those files keep their signatures so this router never changes.
 * Needs [HubServices] filled (HubGraph.install or installFakes) before it composes.
 */
@Composable
fun HubRoot(
    nav: HubBackStack,
    modifier: Modifier = Modifier,
    settings: HubSettings.Values = HubSettings.Values(),
    clock: Clock = Clock.systemDefaultZone(),
    ticking: Boolean = true,
) {
    val screen by nav.current.collectAsState()
    val drive by HubServices.drive.state.collectAsState()
    CompositionLocalProvider(
        LocalHubClock provides clock, LocalHubSettings provides settings, LocalHubTicks provides ticking,
    ) {
        val look = rememberDayLook(settings, clock, ticking)
        HubTheme(settings.theme, colors = look.colors) {
            HubCanvas(modifier) {
                Box(Modifier.fillMaxSize().testTag("hub_root")) {
                    HubBackground(Modifier.fillMaxSize())
                    AnimatedContent(
                        targetState = screen,
                        // Quick swap (PLAN §8 row 23): Amr taps the Home gauge a lot; the default fade felt slow.
                        transitionSpec = { fadeIn(tween(90)) togetherWith fadeOut(tween(60)) },
                        label = "hub-screen",
                    ) { s -> GuestGate(s, nav) { HubScreenContent(s, nav) } }
                    // Over-speed warning over every screen (PLAN §8 row 22): glow + banner + tone until "تمام".
                    val ctx = androidx.compose.ui.platform.LocalContext.current
                    LaunchedEffect(Unit) { warmGaugeFaces(ctx) }
                    // Equalizer sheet (PLAN §8 row 28), opened from any screen's EqButton.
                    EqSheetHost()
                    // Night (FEATURES-v3 F1): the whole screen a little darker after Maghrib; touches pass through.
                    if (look.night && settings.nightDimPercent > 0) {
                        Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = settings.nightDimPercent / 100f)).testTag("hub_night_dim"))
                    }
                    MessageBanner(nav)
                    // Travel mode turned itself on for a long Maps trip (FEATURES-v3 F14): a short pill, tap to open.
                    TravelAutoStartBanner(nav, screen)
                    OverSpeedWarning(drive.speedKmh, settings.speedLimitKmh, drive.hasFix, settings.speedAlertSound)
                    // Cameras, bumps, rest alert and the camera-saved toast (WS7), under the over-speed warning.
                    RoadAlertHost()
                    // The road's own limit when known (WS7), else the setting.
                    OverSpeedWarning(drive.speedKmh, rememberSpeedLimitKmh(), drive.hasFix, settings.speedAlertSound)
                }
            }
        }
    }
}

/** One screen, by its entry point. Kept separate so tests can render a screen without the router. */
@Composable
fun HubScreenContent(screen: HubScreen, nav: HubNavigator) {
    when (screen) {
        HubScreen.WELCOME -> WelcomeScreen(nav)
        HubScreen.HOME -> HomeScreen(nav)
        HubScreen.SPEEDO -> SpeedoScreen(nav)
        HubScreen.PRAYER -> PrayerScreen(nav)
        HubScreen.TRIPS -> TripsScreen(nav)
        HubScreen.FUEL -> FuelScreen(nav)
        HubScreen.MAINT -> MaintScreen(nav)
        HubScreen.VIDEO -> VideoScreen(nav)
        HubScreen.PARKED -> ParkedScreen(nav)
        HubScreen.WAITING -> WaitingScreen(nav)
        // FEATURES-v3 (WS0b): each workstream swaps its placeholder line for its screen's entry point.
        HubScreen.ADHKAR -> AdhkarScreen(nav)
        HubScreen.WALLET -> dev.caraalink.hub.ui.wallet.WalletScreen(nav)
        HubScreen.REPORT -> dev.caraalink.hub.ui.report.ReportScreen(nav)
        HubScreen.PERF -> dev.caraalink.hub.ui.perf.PerfScreen(nav)
        HubScreen.ROAD -> V3Placeholder(R.string.hub_title_road, nav)
        HubScreen.VOICE -> VoiceScreen(nav)
        HubScreen.MESSAGES -> MessagesScreen(nav)
        HubScreen.TRAVEL -> TravelScreen(nav)
        HubScreen.DASHCAM -> V3Placeholder(R.string.hub_title_dashcam, nav)
    }
}

@Composable
private fun V3Placeholder(@StringRes title: Int, nav: HubNavigator) =
    HubPlaceholder(stringResource(title), stringResource(R.string.hub_v3_soon)) { nav.back() }

/**
 * Makes 1 dp equal one prototype pixel: the layout always sees at least 1280x720 dp, whatever the
 * car's resolution (1024x600 becomes 1280x750, 1920x720 stays 1920x720). Font scale is pinned to 1.
 */
@Composable
fun HubCanvas(modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    BoxWithConstraints(modifier.fillMaxSize()) {
        val scale = hubCanvasScale(constraints.maxWidth, constraints.maxHeight)
        CompositionLocalProvider(LocalDensity provides Density(scale, 1f)) {
            Box(Modifier.fillMaxSize()) { content() }
        }
    }
}
