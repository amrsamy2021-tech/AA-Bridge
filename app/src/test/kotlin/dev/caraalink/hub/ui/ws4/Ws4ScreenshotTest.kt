package dev.caraalink.hub.ui.ws4

import android.app.Application
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import com.github.takahirom.roborazzi.captureRoboImage
import dev.caraalink.hub.core.HubBackStack
import dev.caraalink.hub.core.HubScreen
import dev.caraalink.hub.core.HubServices
import dev.caraalink.hub.core.HubSettings
import dev.caraalink.hub.core.fakes.HubFakes
import dev.caraalink.hub.ui.HubRoot
import dev.caraalink.hub.ui.video.LocalVideoPlayerHost
import org.junit.Assume
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.ParameterizedRobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * Goldens for the six WS4 screens x 3 themes, at the car's two sizes (one subclass per size).
 * Files: src/test/screenshots/ws4_<screen>_<size>_t<theme>.png
 */
@RunWith(ParameterizedRobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
abstract class Ws4ScreenshotBase(private val theme: Int, private val size: String) {

    @get:Rule val compose = createComposeRule()

    private val fakes = HubFakes.fixed()

    @Before fun installFakes() = HubServices.installFakes(fakes)

    private fun shot(screen: HubScreen, tag: String, name: String) {
        compose.setContent {
            CompositionLocalProvider(LocalVideoPlayerHost provides FakePlayerHost()) {
                HubRoot(HubBackStack(start = screen), settings = HubSettings.Values(theme = theme), clock = fakes.clock, ticking = false)
            }
        }
        compose.waitForIdle()
        compose.onNodeWithTag(tag).assertExists()
        compose.onRoot().captureRoboImage("src/test/screenshots/ws4_${name}_${size}_t$theme.png")
    }

    /** Refuel sheet (PLAN 8 #11) and its 2 s confirmation, theme 0 only. */
    @Test fun fuelAddSheet() {
        Assume.assumeTrue(theme == 0)
        shotAfter(HubScreen.FUEL, "fuel_add") { compose.onNodeWithTag("fuel_add").performClick() }
    }

    @Test fun fuelSaved() {
        Assume.assumeTrue(theme == 0)
        shotAfter(HubScreen.FUEL, "fuel_saved") {
            compose.onNodeWithTag("fuel_add").performClick()
            compose.waitForIdle()
            compose.mainClock.autoAdvance = false
            compose.onNodeWithTag("fuel_full").performClick()
            compose.onNodeWithTag("fuel_save").performClick()
            compose.mainClock.advanceTimeBy(300)
            compose.onNodeWithTag("fuel_saved").assertExists()
        }
    }

    private fun shotAfter(screen: HubScreen, name: String, act: () -> Unit) {
        compose.setContent {
            CompositionLocalProvider(LocalVideoPlayerHost provides FakePlayerHost()) {
                HubRoot(HubBackStack(start = screen), settings = HubSettings.Values(theme = theme), clock = fakes.clock, ticking = false)
            }
        }
        compose.waitForIdle()
        act()
        if (compose.mainClock.autoAdvance) compose.waitForIdle()
        compose.onRoot().captureRoboImage("src/test/screenshots/ws4_${name}_${size}_t$theme.png")
    }

    @Test fun trips() = shot(HubScreen.TRIPS, "hub_trips", "trips")
    @Test fun fuel() = shot(HubScreen.FUEL, "hub_fuel", "fuel")
    @Test fun maint() = shot(HubScreen.MAINT, "hub_maint", "maint")
    @Test fun speedo() = shot(HubScreen.SPEEDO, "hub_speedo", "speedo")
    @Test fun parked() = shot(HubScreen.PARKED, "hub_parked", "parked")
    @Test fun video() = shot(HubScreen.VIDEO, "hub_video", "video")

    companion object {
        @JvmStatic
        @ParameterizedRobolectricTestRunner.Parameters(name = "theme={0}")
        fun themes(): List<Array<Any>> = listOf(arrayOf<Any>(0), arrayOf<Any>(1), arrayOf<Any>(2))
    }
}

@Config(sdk = [34], application = Application::class, qualifiers = "ar-w1280dp-h720dp-land-mdpi")
class Ws4Screenshot1280Test(theme: Int) : Ws4ScreenshotBase(theme, "1280")

@Config(sdk = [34], application = Application::class, qualifiers = "ar-w1024dp-h600dp-land-mdpi")
class Ws4Screenshot1024Test(theme: Int) : Ws4ScreenshotBase(theme, "1024")
