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
import dev.caraalink.hub.ui.welcome.WelcomeTestHooks
import org.junit.After
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.ParameterizedRobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * The light day theme next to the dark one, same screen, same moment (16:34, before Maghrib), 1280x720:
 * `<screen>_light.png` with `hub_day_light` on, `<screen>_dark.png` with it off. Files: src/test/screenshots/daylight/.
 */
@RunWith(ParameterizedRobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], application = Application::class, qualifiers = "ar-w1280dp-h720dp-land-mdpi")
class DaylightScreenshotTest(private val screen: HubScreen) {

    companion object {
        @JvmStatic
        @ParameterizedRobolectricTestRunner.Parameters(name = "{0}")
        fun params(): List<Array<Any>> = listOf(
            HubScreen.WELCOME, HubScreen.HOME, HubScreen.SPEEDO, HubScreen.PRAYER, HubScreen.TRIPS, HubScreen.FUEL,
            HubScreen.MAINT, HubScreen.PARKED, HubScreen.ADHKAR, HubScreen.WALLET, HubScreen.REPORT, HubScreen.TRAVEL,
        ).map { arrayOf<Any>(it) }
    }

    @get:Rule val compose = createComposeRule()
    private val prefs get() = PreferenceManager.getDefaultSharedPreferences(ApplicationProvider.getApplicationContext())

    @Before fun setUp() {
        prefs.edit().clear().putBoolean(Ws2Prefs.DUA_VOICE, false).commit()
        WelcomeTestHooks.bundledCar = false
    }

    @After fun tearDown() { WelcomeTestHooks.bundledCar = true }

    private fun shot(dayLight: Boolean) {
        val fakes = HubFakes.fixed()
        HubServices.installFakes(fakes)
        fakes.nav.set(null)
        val settings = HubSettings.Values(ownerName = "عمرو", dayLight = dayLight)
        compose.setContent {
            Box(Modifier.size(1280.dp, 720.dp).testTag("dl_frame")) {
                HubRoot(HubBackStack(screen), settings = settings, clock = fakes.clock, ticking = false)
            }
        }
        compose.waitForIdle()
        val look = if (dayLight) "light" else "dark"
        compose.onNodeWithTag("dl_frame").captureRoboImage("src/test/screenshots/daylight/${screen.name.lowercase()}_$look.png")
    }

    @Test fun light() = shot(dayLight = true)

    @Test fun dark() = shot(dayLight = false)
}
