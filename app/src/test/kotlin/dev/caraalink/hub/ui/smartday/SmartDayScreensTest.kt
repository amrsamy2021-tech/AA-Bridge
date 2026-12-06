package dev.caraalink.hub.ui.smartday

import android.app.Application
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.preference.PreferenceManager
import androidx.test.core.app.ApplicationProvider
import dev.caraalink.hub.calc.Adhkar
import dev.caraalink.hub.core.HubBackStack
import dev.caraalink.hub.core.HubScreen
import dev.caraalink.hub.core.HubServices
import dev.caraalink.hub.core.HubSettings
import dev.caraalink.hub.core.fakes.HubFakes
import dev.caraalink.hub.ui.HubRoot
import dev.caraalink.hub.ui.adhkar.ADHKAR_PROGRESS_PREF
import dev.caraalink.hub.ui.parked.ParkMeterStore
import dev.caraalink.hub.ui.welcome.WelcomeTestHooks
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.time.LocalDate
import java.time.LocalDateTime

/** FEATURES-v3 wave 1 behaviour on the car screen: adhkar counting, entry points, night dim, parking meter. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class, qualifiers = "ar-w1280dp-h720dp-land-mdpi")
class SmartDayScreensTest {
    @get:Rule val compose = createComposeRule()
    private val ctx get() = ApplicationProvider.getApplicationContext<Application>()
    private val prefs get() = PreferenceManager.getDefaultSharedPreferences(ctx)

    @Before fun setUp() {
        prefs.edit().clear().commit()
        WelcomeTestHooks.bundledCar = false
    }

    @After fun tearDown() {
        ParkMeterStore.stop(ctx)
        WelcomeTestHooks.bundledCar = true
    }

    private fun show(screen: HubScreen, fakes: HubFakes = HubFakes.fixed(), settings: HubSettings.Values = HubSettings.Values()): HubBackStack {
        HubServices.installFakes(fakes)
        val nav = HubBackStack(screen)
        compose.setContent { HubRoot(nav, settings = settings, clock = fakes.clock, ticking = false) }
        compose.waitForIdle()
        return nav
    }

    @Test fun tappingTheCardCountsAndSaves() {
        val three = Adhkar.ITEMS.indexOfFirst { it.count == 3 }
        prefs.edit().putString(ADHKAR_PROGRESS_PREF, "2026-12-05|EVENING|$three|0").commit()
        show(HubScreen.ADHKAR)
        repeat(3) { compose.onNodeWithTag("adhkar_card").performClick() }
        compose.waitForIdle()
        val saved = Adhkar.decode(prefs.getString(ADHKAR_PROGRESS_PREF, null), LocalDate.of(2026, 12, 5), Adhkar.Session.EVENING)
        assertEquals(Adhkar.Progress(three + 1, 0), saved)
    }

    @Test fun prayerScreenOpensAdhkar() {
        val nav = show(HubScreen.PRAYER)
        compose.onNodeWithTag("prayer_adhkar").performClick()
        compose.waitForIdle()
        assertEquals(HubScreen.ADHKAR, nav.current.value)
    }

    @Test fun prayerScreenHidesAdhkarWhenOff() {
        show(HubScreen.PRAYER, settings = HubSettings.Values(adhkarOn = false))
        compose.onNodeWithTag("prayer_adhkar").assertDoesNotExist()
    }

    @Test fun welcomeAdhkarCardOpensAdhkar() {
        val nav = show(HubScreen.WELCOME) // 16:34: evening adhkar time
        compose.onNodeWithTag("welcome_info_adhkar").performClick()
        compose.waitForIdle()
        assertEquals(HubScreen.ADHKAR, nav.current.value)
    }

    @Test fun welcomeCardsCanBeTurnedOff() {
        show(HubScreen.WELCOME, settings = HubSettings.Values(welcomeSmart = false))
        compose.onNodeWithTag("welcome_info_start").assertDoesNotExist()
    }

    @Test fun nightDimOnlyAtNight() {
        show(HubScreen.HOME)
        compose.onNodeWithTag("hub_night_dim").assertDoesNotExist()
    }

    @Test fun nightDimAfterMaghrib() {
        show(HubScreen.HOME, HubFakes.fixed(LocalDateTime.of(2026, 12, 5, 20, 0)))
        compose.onNodeWithTag("hub_night_dim").assertExists()
    }

    @Test fun meterStartsExtendsAndStops() {
        val fakes = HubFakes.fixed()
        show(HubScreen.PARKED, fakes)
        compose.onNodeWithTag("parked_meter_add_30").performClick()
        compose.waitForIdle()
        compose.onNodeWithTag("parked_meter_left").assertTextContains("0:30")
        compose.onNodeWithTag("parked_meter_add_60").performClick()
        compose.waitForIdle()
        compose.onNodeWithTag("parked_meter_left").assertTextContains("1:30")
        compose.onNodeWithTag("parked_meter_stop").performClick()
        compose.waitForIdle()
        assertNull(ParkMeterStore.meter(ctx).value.endsAtMs)
        compose.onNodeWithTag("parked_meter_left").assertDoesNotExist()
    }
}
