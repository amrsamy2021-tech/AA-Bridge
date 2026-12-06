package dev.caraalink.hub.ui.ws6

import android.app.Application
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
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
 * Goldens for FEATURES-v3 wave 2 (WS6) at 1280x720 and 1024x600: Wallet, the "+ مصروف" sheet, Monthly report,
 * Performance, and Home with the wallet tile. Files: src/test/screenshots/ws6/.
 */
@RunWith(ParameterizedRobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], application = Application::class, qualifiers = "ar-w1280dp-h720dp-land-mdpi")
class Ws6ScreenshotTest(private val size: String) {

    companion object {
        private val SIZES = mapOf("1280x720" to (1280 to 720), "1024x600" to (1024 to 600))

        @JvmStatic
        @ParameterizedRobolectricTestRunner.Parameters(name = "{0}")
        fun params(): List<Array<Any>> = SIZES.keys.map { arrayOf<Any>(it) }
    }

    @get:Rule val compose = createComposeRule()

    @Before fun setUp() {
        PreferenceManager.getDefaultSharedPreferences(ApplicationProvider.getApplicationContext<Application>())
            .edit().clear().putBoolean(Ws2Prefs.DUA_VOICE, false).commit()
    }

    private fun show(screen: HubScreen, fakes: HubFakes, prepare: () -> Unit = {}) {
        HubServices.installFakes(fakes)
        fakes.nav.set(null)
        prepare()
        val (w, h) = SIZES.getValue(size)
        compose.setContent {
            Box(Modifier.size(w.dp, h.dp).testTag("ws6_frame")) {
                HubRoot(HubBackStack(screen), settings = HubSettings.Values(ownerName = "عمرو"), clock = fakes.clock, ticking = false)
            }
        }
        compose.waitForIdle()
    }

    private fun capture(name: String) =
        compose.onNodeWithTag("ws6_frame").captureRoboImage("src/test/screenshots/ws6/${name}_$size.png")

    @Test fun wallet() {
        show(HubScreen.WALLET, HubFakes.fixed())
        capture("wallet")
    }

    @Test fun walletLastMonth() {
        show(HubScreen.WALLET, HubFakes.fixed())
        compose.onNodeWithTag("wallet_month").performClick()
        compose.waitForIdle()
        capture("wallet_last_month")
    }

    @Test fun expenseSheet() {
        show(HubScreen.WALLET, HubFakes.fixed())
        compose.onNodeWithTag("wallet_add").performClick()
        compose.onNodeWithTag("expense_cat_parking").performClick()
        listOf("1", "5", "0").forEach { compose.onNodeWithTag("key_$it").performClick() }
        compose.waitForIdle()
        capture("expense_sheet")
    }

    @Test fun report() {
        show(HubScreen.REPORT, HubFakes.fixed(Ws6Fixtures.REPORT_TIME)) {
            HubServices.trips = Ws6Fixtures.Trips(Ws6Fixtures.monthTrips())
            HubServices.driveEvents = Ws6Fixtures.Events(Ws6Fixtures.events())
        }
        capture("report")
    }

    @Test fun reportEmpty() {
        show(HubScreen.REPORT, HubFakes.fixed()) {
            HubServices.trips = Ws6Fixtures.Trips(emptyList())
            HubServices.driveEvents = Ws6Fixtures.Events(emptyList())
        }
        capture("report_empty")
    }

    @Test fun performance() {
        show(HubScreen.PERF, HubFakes.fixed())
        capture("perf")
    }

    @Test fun performanceBraking() {
        show(HubScreen.PERF, HubFakes.fixed())
        compose.onNodeWithTag("perf_brake_100_0").performClick()
        compose.waitForIdle()
        capture("perf_brake")
    }

    @Test fun homeWithWalletTile() {
        show(HubScreen.HOME, HubFakes.fixed())
        capture("home_wallet")
    }
}
