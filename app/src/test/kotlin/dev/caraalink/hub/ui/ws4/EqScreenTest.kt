package dev.caraalink.hub.ui.ws4

import android.app.Application
import androidx.compose.ui.test.click
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.preference.PreferenceManager
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.github.takahirom.roborazzi.captureRoboImage
import dev.caraalink.hub.audio.eq.EqPrefs
import dev.caraalink.hub.audio.eq.EqPreset
import dev.caraalink.hub.audio.eq.EqSettings
import dev.caraalink.hub.core.HubBackStack
import dev.caraalink.hub.core.HubScreen
import dev.caraalink.hub.core.HubServices
import dev.caraalink.hub.core.HubSettings
import dev.caraalink.hub.core.fakes.HubFakes
import dev.caraalink.hub.ui.HubRoot
import dev.caraalink.hub.ui.eq.EqSheet
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** PLAN §8 row 28: the equalizer sheet on the car, opened from Home; every control writes the shared prefs. */
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], application = Application::class, qualifiers = "ar-w1280dp-h720dp-land-mdpi")
class EqScreenTest {

    @get:Rule val compose = createComposeRule()

    private val fakes = HubFakes.fixed()
    private val prefs = PreferenceManager.getDefaultSharedPreferences(ApplicationProvider.getApplicationContext())
    private fun saved(): EqSettings = EqPrefs.read(prefs)

    @Before fun setUp() {
        prefs.edit().clear().commit()
        HubServices.installFakes(fakes)
    }

    @After fun tearDown() = EqSheet.close()

    private fun openFromHome() {
        compose.setContent {
            HubRoot(HubBackStack(HubScreen.HOME), settings = HubSettings.Values(speedLimitKmh = 200), clock = fakes.clock, ticking = false)
        }
        compose.onNodeWithTag("eq_open").performClick()
        compose.waitForIdle()
        compose.onNodeWithTag("eq_sheet").assertExists()
    }

    @Test fun sheetMatchesTheMockup() {
        openFromHome()
        compose.onRoot().captureRoboImage("src/test/screenshots/ws4_eq_1280_t0.png")
    }

    @Test fun presetChipSavesItsCurve() {
        openFromHome()
        compose.onNodeWithTag("eq_preset_rock").performClick()
        compose.waitForIdle()
        assertEquals("rock", saved().preset)
        assertEquals(EqPreset.ROCK.gains, saved().bands)
    }

    @Test fun draggingTheLowestBandMakesItCustom() {
        openFromHome()
        compose.onNodeWithTag("eq_curve").performTouchInput {
            down(centerLeft.copy(x = 50f))
            moveTo(topLeft.copy(x = 50f, y = 2f))
            up()
        }
        compose.waitForIdle()
        assertEquals(EqSettings.CUSTOM, saved().preset)
        assertEquals(12, saved().bands[0])
        assertEquals(EqPreset.CAR.gains.drop(1), saved().bands.drop(1))
    }

    @Test fun knobsSwitchesAndBalanceSave() {
        openFromHome()
        compose.onNodeWithTag("eq_knob_bass").performClick() // 55 → 70
        compose.onNodeWithTag("eq_speed").performClick()
        compose.onNodeWithTag("eq_balance").performTouchInput { click(centerRight.copy(x = right - 1f)) }
        compose.onNodeWithTag("eq_on").performClick()
        compose.waitForIdle()
        val s = saved()
        assertEquals(70, s.bass)
        assertFalse(s.speedVolume)
        assertEquals(true, s.balance > 95)
        assertFalse(s.on)
    }

    @Test fun backClosesTheSheet() {
        openFromHome()
        compose.onNodeWithTag("hub_back").performClick()
        compose.waitForIdle()
        compose.onNodeWithTag("eq_sheet").assertDoesNotExist()
        compose.onNodeWithTag("hub_home").assertExists()
    }
}
