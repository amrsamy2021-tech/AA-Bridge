package dev.caraalink.hub.ui.ws4

import android.app.Application
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.github.takahirom.roborazzi.captureRoboImage
import dev.caraalink.hub.core.HubBackStack
import dev.caraalink.hub.core.HubScreen
import dev.caraalink.hub.core.HubServices
import dev.caraalink.hub.core.HubSettings
import dev.caraalink.hub.core.fakes.HubFakes
import dev.caraalink.hub.ui.HubRoot
import dev.caraalink.hub.ui.speedo.AlertChannel
import dev.caraalink.hub.ui.speedo.LocalOverSpeedSound
import dev.caraalink.hub.ui.speedo.alertChannels
import dev.caraalink.hub.ui.speedo.OVERSPEED_BEEP_MS
import dev.caraalink.hub.ui.speedo.OverSpeed
import dev.caraalink.hub.ui.speedo.OverSpeedSound
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** PLAN §8 row 22: over-speed glow + banner + repeating tone until "تمام"; re-arms 5 km/h under the limit. */
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], application = Application::class, qualifiers = "ar-w1280dp-h720dp-land-mdpi")
class OverSpeedTest {

    @get:Rule val compose = createComposeRule()

    private val fakes = HubFakes.fixed()
    private val sound = object : OverSpeedSound {
        var begins = 0; var beeps = 0; var ends = 0
        override fun begin() { begins++ }
        override fun beep() { beeps++ }
        override fun end() { ends++ }
    }

    @Before fun install() = HubServices.installFakes(fakes)

    private fun render(screen: HubScreen, soundOn: Boolean = true) {
        compose.setContent {
            CompositionLocalProvider(LocalOverSpeedSound provides sound) {
                HubRoot(HubBackStack(screen), settings = HubSettings.Values(speedLimitKmh = 90, speedAlertSound = soundOn),
                    clock = fakes.clock, ticking = false)
            }
        }
        compose.waitForIdle()
    }

    @Test fun beepRouteFollowsFocus() {
        assertEquals(listOf(AlertChannel.NAVIGATION, AlertChannel.MEDIA), alertChannels(focusGranted = true))
        assertEquals(listOf(AlertChannel.MEDIA, AlertChannel.NAVIGATION), alertChannels(focusGranted = false))
    }

    @Test fun stateMachine() {
        val s = OverSpeed()
        assertEquals(OverSpeed.Phase.NONE, s.update(80f, 90))
        assertEquals(OverSpeed.Phase.ALERT, s.update(95f, 90))
        s.acknowledge()
        assertEquals(OverSpeed.Phase.ACKED, s.phase)
        assertEquals(OverSpeed.Phase.ACKED, s.update(100f, 90))
        assertEquals(OverSpeed.Phase.NONE, s.update(88f, 90)) // under, but not 5 under: still acknowledged
        assertEquals(OverSpeed.Phase.ACKED, s.update(92f, 90))
        assertEquals(OverSpeed.Phase.NONE, s.update(85f, 90)) // 5 under: re-armed
        assertEquals(OverSpeed.Phase.ALERT, s.update(91f, 90))
        assertEquals(OverSpeed.Phase.NONE, s.update(120f, 90, hasFix = false))
    }

    @Test fun alertBeepsUntilOkThenThinEdgeAndRearm() {
        render(HubScreen.TRIPS)
        compose.mainClock.autoAdvance = false
        fakes.drive.setSpeed(112f)
        compose.mainClock.advanceTimeBy(OVERSPEED_BEEP_MS * 2 + 500)
        compose.onNodeWithTag("overspeed_banner").assertExists()
        compose.onNodeWithTag("overspeed_glow").assertExists()
        assertEquals(1, sound.begins)
        assertTrue("beeps=${sound.beeps}", sound.beeps >= 2)

        compose.onNodeWithTag("overspeed_ok").performClick()
        compose.mainClock.advanceTimeBy(OVERSPEED_BEEP_MS * 2)
        val after = sound.beeps
        compose.onNodeWithTag("overspeed_banner").assertDoesNotExist()
        compose.onNodeWithTag("overspeed_edge").assertExists()
        assertTrue(sound.ends >= 1)
        compose.mainClock.advanceTimeBy(OVERSPEED_BEEP_MS * 2)
        assertEquals(after, sound.beeps)

        fakes.drive.setSpeed(80f) // 10 under: re-armed
        compose.mainClock.advanceTimeBy(500)
        compose.onNodeWithTag("overspeed_edge").assertDoesNotExist()
        fakes.drive.setSpeed(100f)
        compose.mainClock.advanceTimeBy(500)
        compose.onNodeWithTag("overspeed_banner").assertExists()
        compose.mainClock.autoAdvance = true
    }

    @Test fun soundOffStillShowsBannerButNoTone() {
        render(HubScreen.HOME, soundOn = false)
        compose.mainClock.autoAdvance = false
        fakes.drive.setSpeed(120f)
        compose.mainClock.advanceTimeBy(OVERSPEED_BEEP_MS * 2)
        compose.onNodeWithTag("overspeed_banner").assertExists()
        assertEquals(0, sound.beeps)
        compose.mainClock.autoAdvance = true
    }

    @Test fun golden() {
        render(HubScreen.SPEEDO, soundOn = false)
        fakes.drive.setSpeed(112f)
        compose.waitForIdle()
        compose.onRoot().captureRoboImage("src/test/screenshots/ws4_overspeed_1280_t0.png")
    }
}
