package dev.caraalink.hub.ui.ws4

import android.app.Application
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.assertCountEquals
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
import androidx.preference.PreferenceManager
import androidx.test.core.app.ApplicationProvider
import dev.caraalink.hub.ui.speedo.SpeedoStyle
import dev.caraalink.hub.ui.speedo.StyledSpeedGauge
import dev.caraalink.hub.ui.speedo.GaugeNight
import dev.caraalink.hub.ui.theme.Hub
import dev.caraalink.hub.ui.theme.HubTheme
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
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

    /** The three photoreal speedometers (PLAN 8 #12), theme 0 only. */
    @Test fun speedoRace() = styledSpeedo("race")
    @Test fun speedoLux() = styledSpeedo("lux")
    @Test fun speedoHud() = styledSpeedo("hud")

    /** The gauge alone at 72 km/h, limit 90 (the fakes drive at 0), like the review renders. */
    private fun styledSpeedo(key: String) {
        Assume.assumeTrue(theme == 0)
        compose.setContent {
            HubTheme(theme) {
                Box(Modifier.fillMaxSize().background(Hub.colors.background), contentAlignment = Alignment.Center) {
                    Row(horizontalArrangement = Arrangement.spacedBy(40.dp), verticalAlignment = Alignment.CenterVertically) {
                        StyledSpeedGauge(SpeedoStyle.of(key), 72f, 90, 460.dp)
                        StyledSpeedGauge(SpeedoStyle.of(key), 72f, 90, 300.dp, faceBrightness = GaugeNight.DEFAULT)
                    }
                }
            }
        }
        compose.waitForIdle()
        compose.onAllNodesWithTag("speed_gauge_$key", useUnmergedTree = true).assertCountEquals(2)
        compose.onRoot().captureRoboImage("src/test/screenshots/ws4_speedo_${key}_${size}_t$theme.png")
    }

    @Test fun tappingTheGaugeCyclesStyles() {
        Assume.assumeTrue(theme == 0 && size == "1280")
        val prefs = PreferenceManager.getDefaultSharedPreferences(ApplicationProvider.getApplicationContext<android.content.Context>())
        prefs.edit().remove(SpeedoStyle.PREF).commit()
        compose.setContent {
            CompositionLocalProvider(LocalVideoPlayerHost provides FakePlayerHost()) {
                HubRoot(HubBackStack(start = HubScreen.SPEEDO), settings = HubSettings.Values(theme = theme), clock = fakes.clock, ticking = false)
            }
        }
        compose.onNodeWithTag("speedo_gauge").performClick()
        compose.waitForIdle()
        compose.onNodeWithTag("speed_gauge_race", useUnmergedTree = true).assertExists()
        org.junit.Assert.assertEquals("race", prefs.getString(SpeedoStyle.PREF, null))
        repeat(3) { compose.onNodeWithTag("speedo_gauge").performClick() }
        compose.waitForIdle()
        org.junit.Assert.assertEquals("cockpit", prefs.getString(SpeedoStyle.PREF, null))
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
