package dev.caraalink.hub.ui.ws2

import android.app.Application
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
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
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.ParameterizedRobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * Goldens for the WS2 screens: Home, Welcome, Waiting, Prayer x 1280x720 and 1024x600 x three themes,
 * in Arabic with the prototype's sample data (Sat 5 Dec 2026, 16:34 Cairo). Files: src/test/screenshots/ws2/.
 */
@RunWith(ParameterizedRobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], application = Application::class, qualifiers = "ar-w1280dp-h720dp-land-mdpi")
class Ws2ScreenshotTest(private val screen: HubScreen, private val size: String, private val theme: Int) {

    companion object {
        /** Car screen sizes in px; the test display is mdpi, so 1 dp = 1 px. */
        private val SIZES = mapOf("1280x720" to (1280 to 720), "1024x600" to (1024 to 600))
        private val THEMES = listOf("blue", "green", "purple")

        @JvmStatic
        @ParameterizedRobolectricTestRunner.Parameters(name = "{0}_{1}_{2}")
        fun params(): List<Array<Any>> =
            listOf(HubScreen.HOME, HubScreen.WELCOME, HubScreen.WAITING, HubScreen.PRAYER).flatMap { s ->
                SIZES.keys.flatMap { z -> THEMES.indices.map { t -> arrayOf<Any>(s, z, t) } }
            }
    }

    @get:Rule val compose = createComposeRule()
    private val fakes = HubFakes.fixed()

    @Before fun setUp() {
        HubServices.installFakes(fakes)
        fakes.nav.set(null) // the prototype's Home shows the qibla card (no route running)
        PreferenceManager.getDefaultSharedPreferences(ApplicationProvider.getApplicationContext())
            .edit().putBoolean(Ws2Prefs.DUA_VOICE, false).commit()
    }

    @Test fun golden() {
        val (w, h) = SIZES.getValue(size)
        compose.setContent {
            // A frame of the car screen's size: HubCanvas scales from its constraints, as on the real display.
            Box(Modifier.size(w.dp, h.dp).testTag("ws2_frame")) {
                HubRoot(HubBackStack(screen), settings = HubSettings.Values(theme = theme, ownerName = "عمرو"),
                    clock = fakes.clock, ticking = false)
            }
        }
        compose.waitForIdle()
        compose.onNodeWithTag("ws2_frame").captureRoboImage(
            "src/test/screenshots/ws2/${screen.name.lowercase()}_${size}_${THEMES[theme]}.png",
        )
    }
}
