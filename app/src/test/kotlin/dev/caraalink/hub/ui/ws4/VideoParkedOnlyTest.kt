package dev.caraalink.hub.ui.ws4

import android.app.Application
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.test.ext.junit.runners.AndroidJUnit4
import dev.caraalink.hub.core.HubBackStack
import dev.caraalink.hub.core.HubScreen
import dev.caraalink.hub.core.HubServices
import dev.caraalink.hub.core.HubSettings
import dev.caraalink.hub.core.fakes.HubFakes
import dev.caraalink.hub.ui.HubRoot
import dev.caraalink.hub.ui.video.LocalVideoPlayerHost
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** C-1 from PLAN.md; C-2/C-3 now check video plays any time (Amr, 2026-12-05), through the real HubRoot and back stack. */
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], application = Application::class, qualifiers = "ar-w1280dp-h720dp-land-mdpi")
class VideoParkedOnlyTest {

    @get:Rule val compose = createComposeRule()

    private val fakes = HubFakes.fixed()
    private val host = FakePlayerHost()

    @Before fun installFakes() = HubServices.installFakes(fakes)

    private fun render(nav: HubBackStack) {
        compose.setContent {
            CompositionLocalProvider(LocalVideoPlayerHost provides host) {
                HubRoot(nav, settings = HubSettings.Values(), clock = fakes.clock, ticking = false)
            }
        }
        compose.waitForIdle()
    }

    // C-1: the Android Auto tile calls openAndroidAuto() once, also after visiting a WS4 screen.
    @Test
    fun c1_androidAutoTileAfterSecondaryScreen() {
        var opened = 0
        val nav = HubBackStack(onOpenAndroidAuto = { opened++ })
        render(nav)
        compose.onNodeWithTag("tile_fuel").performClick()
        compose.waitForIdle()
        compose.onNodeWithTag("hub_fuel").assertExists()
        compose.onNodeWithTag("hub_back").performClick()
        compose.waitForIdle()
        compose.onNodeWithTag("tile_aa").performClick()
        compose.waitForIdle()
        assertEquals(1, opened)
    }

    // C-2 (changed 2026-12-05, Amr: video any time): opening Video while moving creates the player, no lock.
    @Test
    fun c2_videoWhileMovingOpensPlayer() {
        fakes.drive.setSpeed(60f)
        val nav = HubBackStack()
        render(nav)
        compose.onNodeWithTag("tile_video").performClick()
        compose.waitForIdle()
        assertEquals(HubScreen.VIDEO, nav.current.value)
        compose.onNodeWithTag("video_player").assertExists()
        assertEquals(1, host.created)
    }

    // C-3 (changed): playing, then the car moves: nothing pauses the video.
    @Test
    fun c3_keepsPlayingWhenCarMoves() {
        val nav = HubBackStack(start = HubScreen.VIDEO)
        render(nav)
        compose.onNodeWithTag("video_player").assertExists()
        assertEquals(1, host.created)

        compose.mainClock.autoAdvance = false
        fakes.drive.setSpeed(40f)
        compose.mainClock.advanceTimeBy(2_000)
        compose.mainClock.autoAdvance = true
        compose.waitForIdle()
        assertEquals(0, host.pauses)
        compose.onNodeWithTag("video_player").assertExists()
        assertEquals(1, host.created)
    }
}
