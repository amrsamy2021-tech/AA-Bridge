package dev.caraalink.hub.ui.travel

import android.app.Application
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onRoot
import androidx.preference.PreferenceManager
import androidx.test.core.app.ApplicationProvider
import com.github.takahirom.roborazzi.captureRoboImage
import dev.caraalink.hub.core.HubBackStack
import dev.caraalink.hub.core.HubScreen
import dev.caraalink.hub.core.HubServices
import dev.caraalink.hub.core.HubSettings
import dev.caraalink.hub.core.fakes.HubFakes
import dev.caraalink.hub.travel.TravelServices
import dev.caraalink.hub.travel.TravelView
import dev.caraalink.hub.ui.HubRoot
import org.junit.After
import org.junit.Assume
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.ParameterizedRobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * Goldens for travel mode (FEATURES-v3 F14): the trip dashboard x 3 themes, the destination picker and a
 * Maps-started trip, at the car's two sizes. Files: src/test/screenshots/travel/travel_<state>_<size>_t<theme>.png
 */
@RunWith(ParameterizedRobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
abstract class TravelScreenshotBase(private val theme: Int, private val size: String) {

    @get:Rule val compose = createComposeRule()
    private val fakes = HubFakes.fixed()
    private val source = FixedTravelSource()

    @Before fun setUp() {
        PreferenceManager.getDefaultSharedPreferences(ApplicationProvider.getApplicationContext()).edit().clear().commit()
        HubServices.installFakes(fakes)
        TravelServices.override = source
    }

    @After fun tearDown() { TravelServices.override = null }

    private fun shot(view: TravelView?, name: String) {
        source.set(view)
        compose.setContent {
            HubRoot(HubBackStack(start = HubScreen.TRAVEL), settings = HubSettings.Values(theme = theme), clock = fakes.clock, ticking = false)
        }
        compose.waitForIdle()
        compose.onNodeWithTag("hub_travel").assertExists()
        compose.onRoot().captureRoboImage("src/test/screenshots/travel/travel_${name}_${size}_t$theme.png")
    }

    @Test fun trip() = shot(TravelSamples.active(fakes.clock.millis()), "trip")

    @Test fun picker() {
        Assume.assumeTrue(theme == 0)
        shot(null, "picker")
    }

    @Test fun startedByMaps() {
        Assume.assumeTrue(theme == 0)
        shot(TravelSamples.mapsOnly(fakes.clock.millis()), "maps")
    }

    companion object {
        @JvmStatic
        @ParameterizedRobolectricTestRunner.Parameters(name = "theme={0}")
        fun params(): List<Array<Any>> = (0..2).map { arrayOf<Any>(it) }
    }
}

@Config(sdk = [34], application = Application::class, qualifiers = "ar-w1280dp-h720dp-land-mdpi")
class TravelScreenshot1280Test(theme: Int) : TravelScreenshotBase(theme, "1280")

@Config(sdk = [34], application = Application::class, qualifiers = "ar-w1024dp-h600dp-land-mdpi")
class TravelScreenshot1024Test(theme: Int) : TravelScreenshotBase(theme, "1024")
