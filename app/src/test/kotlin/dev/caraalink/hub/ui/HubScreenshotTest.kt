package dev.caraalink.hub.ui

import android.app.Application
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.github.takahirom.roborazzi.captureRoboImage
import dev.caraalink.hub.core.HubBackStack
import dev.caraalink.hub.core.HubScreen
import dev.caraalink.hub.core.HubServices
import dev.caraalink.hub.core.HubSettings
import dev.caraalink.hub.core.fakes.HubFakes
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * Screenshot harness for car screens: Robolectric renders HubRoot at the car's 1280x720 in Arabic with the
 * prototype's fixed sample data, and Roborazzi compares it with the golden in src/test/screenshots.
 * Workstreams copy [render] for their own screens, sizes and themes.
 */
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], application = Application::class, qualifiers = "ar-w1280dp-h720dp-land-mdpi")
class HubScreenshotTest {

    @get:Rule val compose = createComposeRule()

    private val fakes = HubFakes.fixed()

    @Before fun installFakes() = HubServices.installFakes(fakes)

    private fun render(nav: HubBackStack, theme: Int = 0) {
        compose.setContent {
            HubRoot(nav, settings = HubSettings.Values(theme = theme), clock = fakes.clock, ticking = false)
        }
        compose.waitForIdle()
    }

    @Test
    fun homeBlue1280() {
        render(HubBackStack())
        compose.onNodeWithTag("hub_home").assertExists()
        compose.onRoot().captureRoboImage()
    }

    // C-1: the Android Auto tile asks the session to open AA, once.
    @Test
    fun androidAutoTileOpensAndroidAutoOnce() {
        var opened = 0
        val nav = HubBackStack(onOpenAndroidAuto = { opened++ })
        render(nav)
        compose.onNodeWithTag("tile_aa").performClick()
        assertEquals(1, opened)
        assertEquals(HubScreen.HOME, nav.current.value)
    }

    @Test
    fun tileOpensItsScreenAndBackReturns() {
        val nav = HubBackStack()
        render(nav)
        compose.onNodeWithTag("tile_trips").performClick()
        compose.waitForIdle()
        assertEquals(HubScreen.TRIPS, nav.current.value)
        compose.onNodeWithTag("hub_back").performClick()
        compose.waitForIdle()
        assertEquals(HubScreen.HOME, nav.current.value)
    }

    @Test
    fun overLimitEdgeFollowsSpeed() {
        render(HubBackStack())
        fakes.drive.setSpeed(120f)
        compose.waitForIdle()
        compose.onNodeWithTag("over_limit_banner").assertExists()
        fakes.drive.setSpeed(40f)
        compose.waitForIdle()
        compose.onNodeWithTag("over_limit_banner").assertDoesNotExist()
    }
}
