package dev.caraalink.hub.ui.ws8

import android.app.Application
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onRoot
import com.github.takahirom.roborazzi.captureRoboImage
import dev.caraalink.hub.core.HubBackStack
import dev.caraalink.hub.core.HubScreen
import dev.caraalink.hub.core.HubServices
import dev.caraalink.hub.core.HubSettings
import dev.caraalink.hub.core.VoiceState
import dev.caraalink.hub.core.fakes.HubFakes
import dev.caraalink.hub.guest.GuestMode
import dev.caraalink.hub.ui.HubRoot
import org.junit.After
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.ParameterizedRobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * Goldens for the WS8 car screens (voice: listening / answer / question / failed, driving mode with and
 * without messages, guest PIN pad, Home with the mic and badges) × 3 themes × the car's two sizes.
 * Files: src/test/screenshots/ws8/<screen>_<size>_t<theme>.png
 */
@RunWith(ParameterizedRobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
abstract class Ws8ScreenshotBase(private val theme: Int, private val size: String) {

    @get:Rule val compose = createComposeRule()

    private val fakes = HubFakes.fixed()

    @Before fun installFakes() {
        HubServices.installFakes(fakes)
        GuestMode.setForTest(false)
    }

    @After fun reset() = GuestMode.setForTest(false)

    private fun shot(screen: HubScreen, tag: String, name: String, settings: HubSettings.Values = HubSettings.Values(theme = theme), then: () -> Unit = {}) {
        compose.setContent { HubRoot(HubBackStack(start = screen), settings = settings, clock = fakes.clock, ticking = false) }
        compose.waitForIdle()
        then()
        compose.waitForIdle()
        compose.onNodeWithTag(tag).assertExists()
        compose.onRoot().captureRoboImage("src/test/screenshots/ws8/${name}_${size}_t$theme.png")
    }

    @Test fun voiceListening() = shot(HubScreen.VOICE, "hub_voice", "voice_listening") {
        fakes.voice.stateFlow.value = VoiceState.Heard("روّحني", final = false)
    }

    @Test fun voiceAnswer() = shot(HubScreen.VOICE, "voice_result", "voice_answer") {
        fakes.voice.stateFlow.value = VoiceState.Done("فين ركنت", "ركنت من ساعة عند شارع التسعين.")
    }

    @Test fun voiceQuestion() = shot(HubScreen.VOICE, "voice_yes", "voice_question") {
        fakes.voice.stateFlow.value = VoiceState.Confirm("رد بأنا سايق", "أبعت لـأحمد «أنا سايق»؟")
    }

    @Test fun voiceFailed() = shot(HubScreen.VOICE, "voice_retry", "voice_failed") {
        fakes.voice.stateFlow.value = VoiceState.Failed("مسمعتش حاجة، جرّب تاني.")
    }

    @Test fun messages() {
        fakes.messages.list.value = Ws8Samples.inbox(fakes)
        shot(HubScreen.MESSAGES, "msg_current", "messages", HubSettings.Values(theme = theme, autoReplyOn = true))
    }

    @Test fun messagesEmpty() = shot(HubScreen.MESSAGES, "msg_empty", "messages_empty")

    @Test fun guestPin() {
        GuestMode.setForTest(true)
        shot(HubScreen.TRIPS, "guest_pin", "guest_pin")
    }

    @Test fun homeWithVoiceAndBadges() {
        fakes.messages.list.value = Ws8Samples.inbox(fakes)
        GuestMode.setForTest(true)
        shot(HubScreen.HOME, "voice_mic", "home_voice")
    }

    companion object {
        @JvmStatic
        @ParameterizedRobolectricTestRunner.Parameters(name = "theme={0}")
        fun themes() = listOf(arrayOf<Any>(0), arrayOf<Any>(1), arrayOf<Any>(2))
    }
}

@Config(sdk = [34], application = Application::class, qualifiers = "ar-w1280dp-h720dp-land-mdpi")
class Ws8Screenshot1280Test(theme: Int) : Ws8ScreenshotBase(theme, "1280")

@Config(sdk = [34], application = Application::class, qualifiers = "ar-w1024dp-h600dp-land-mdpi")
class Ws8Screenshot1024Test(theme: Int) : Ws8ScreenshotBase(theme, "1024")
