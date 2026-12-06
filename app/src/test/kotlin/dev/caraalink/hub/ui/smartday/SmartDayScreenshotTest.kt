package dev.caraalink.hub.ui.smartday

import android.app.Application
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.unit.dp
import androidx.preference.PreferenceManager
import androidx.test.core.app.ApplicationProvider
import com.github.takahirom.roborazzi.captureRoboImage
import dev.caraalink.hub.calc.Ws2Prefs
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
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.ParameterizedRobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.chrono.HijrahDate

/**
 * Goldens for FEATURES-v3 wave 1 (smart day) at 1280x720 and 1024x600: Adhkar, Home at night, Home and
 * Welcome in Ramadan, Parked with the meter running. Files: src/test/screenshots/smartday/.
 */
@RunWith(ParameterizedRobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], application = Application::class, qualifiers = "ar-w1280dp-h720dp-land-mdpi")
class SmartDayScreenshotTest(private val size: String) {

    companion object {
        private val SIZES = mapOf("1280x720" to (1280 to 720), "1024x600" to (1024 to 600))

        @JvmStatic
        @ParameterizedRobolectricTestRunner.Parameters(name = "{0}")
        fun params(): List<Array<Any>> = SIZES.keys.map { arrayOf<Any>(it) }

        /** 14 Ramadan 1448, 16:30 in Cairo: 27 minutes to iftar. */
        val RAMADAN_TIME: LocalDateTime = LocalDate.from(HijrahDate.of(1448, 9, 14)).atTime(LocalTime.of(16, 30))
    }

    @get:Rule val compose = createComposeRule()
    private val prefs get() = PreferenceManager.getDefaultSharedPreferences(ApplicationProvider.getApplicationContext())

    @Before fun setUp() {
        prefs.edit().clear().putBoolean(Ws2Prefs.DUA_VOICE, false).commit()
        WelcomeTestHooks.bundledCar = false
    }

    @After fun tearDown() { WelcomeTestHooks.bundledCar = true }

    private fun shot(screen: HubScreen, name: String, fakes: HubFakes = HubFakes.fixed(), settings: HubSettings.Values = HubSettings.Values(ownerName = "عمرو")) {
        HubServices.installFakes(fakes)
        fakes.nav.set(null)
        val (w, h) = SIZES.getValue(size)
        compose.setContent {
            Box(Modifier.size(w.dp, h.dp).testTag("sd_frame")) {
                HubRoot(HubBackStack(screen), settings = settings, clock = fakes.clock, ticking = false)
            }
        }
        compose.waitForIdle()
        compose.onNodeWithTag("sd_frame").captureRoboImage("src/test/screenshots/smartday/${name}_$size.png")
    }

    @Test fun adhkarEvening() {
        // Third item, said once: shows the counter and the progress bar mid-way.
        prefs.edit().putString(ADHKAR_PROGRESS_PREF, "2026-12-05|EVENING|5|1").commit()
        shot(HubScreen.ADHKAR, "adhkar_evening")
    }

    @Test fun homeAtNight() = shot(HubScreen.HOME, "home_night", HubFakes.fixed(LocalDateTime.of(2026, 12, 5, 20, 15)))

    @Test fun homeInRamadan() = shot(HubScreen.HOME, "home_ramadan", HubFakes.fixed(RAMADAN_TIME))

    @Test fun welcomeInRamadan() = shot(HubScreen.WELCOME, "welcome_ramadan", HubFakes.fixed(RAMADAN_TIME))

    @Test fun parkedWithMeter() {
        val fakes = HubFakes.fixed()
        ParkMeterStore.add(ApplicationProvider.getApplicationContext(), 72, fakes.clock.millis())
        shot(HubScreen.PARKED, "parked_meter", fakes)
        ParkMeterStore.stop(ApplicationProvider.getApplicationContext())
    }
}
