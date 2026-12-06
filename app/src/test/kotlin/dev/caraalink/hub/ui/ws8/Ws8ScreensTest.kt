package dev.caraalink.hub.ui.ws8

import android.app.Application
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.test.core.app.ApplicationProvider
import dev.caraalink.hub.core.HubBackStack
import dev.caraalink.hub.core.HubScreen
import dev.caraalink.hub.core.HubServices
import dev.caraalink.hub.core.HubSettings
import dev.caraalink.hub.core.VoiceSource
import dev.caraalink.hub.core.VoiceState
import dev.caraalink.hub.core.fakes.HubFakes
import dev.caraalink.hub.guest.GuestMode
import dev.caraalink.hub.ui.HubRoot
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** C-GM-1 on the car screen, and the WS8 screens' buttons. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class, qualifiers = "ar-w1280dp-h720dp-land-mdpi")
class Ws8ScreensTest {

    @get:Rule val compose = createComposeRule()

    private val fakes = HubFakes.fixed()
    private val app = ApplicationProvider.getApplicationContext<Application>()

    @Before fun setUp() {
        HubServices.installFakes(fakes)
        GuestMode.setPin(app, null)
        GuestMode.setForTest(false)
    }

    @After fun tearDown() {
        GuestMode.setPin(app, null)
        GuestMode.setForTest(false)
    }

    private fun show(start: HubScreen, settings: HubSettings.Values = HubSettings.Values()): HubBackStack {
        val nav = HubBackStack(start = start)
        compose.setContent { HubRoot(nav, settings = settings, clock = fakes.clock, ticking = false) }
        compose.waitForIdle()
        return nav
    }

    private fun type(pin: String) = pin.forEach { compose.onNodeWithTag("guest_key_$it").performClick() }

    @Test fun guestLocksPrivateTilesAndThePinUnlocks() {
        GuestMode.setPin(app, "2580")
        GuestMode.setForTest(true)
        show(HubScreen.HOME)
        compose.onNodeWithTag("eq_open").assertDoesNotExist()
        compose.onNodeWithTag("tile_prayer").performClick()
        compose.onNodeWithTag("hub_prayer").assertExists() // allowed
        compose.onNodeWithTag("hub_back").performClick()
        compose.onNodeWithTag("tile_trips").performClick()
        compose.onNodeWithTag("guest_pin").assertExists() // locked
        type("2580")
        compose.waitForIdle()
        assertFalse(GuestMode.active.value)
        compose.onNodeWithTag("guest_pin").assertDoesNotExist()
    }

    @Test fun fiveWrongPinsWaitThirtySeconds() {
        GuestMode.setPin(app, "2580")
        GuestMode.setForTest(true)
        show(HubScreen.FUEL)
        repeat(4) { type("1111") }
        compose.onNodeWithTag("guest_note").assertTextContains("1", substring = true)
        type("1111")
        compose.onNodeWithTag("guest_note").assertTextContains("30", substring = true)
        type("2580") // ignored while waiting
        assertTrue(GuestMode.active.value)
    }

    @Test fun guestChipAsksForThePinOnAnyScreen() {
        GuestMode.setPin(app, "2580")
        GuestMode.setForTest(true)
        show(HubScreen.HOME)
        compose.onNodeWithTag("guest_chip").performClick()
        compose.onNodeWithTag("guest_pin").assertExists()
        compose.onNodeWithTag("hub_back").performClick()
        compose.onNodeWithTag("hub_home").assertExists()
        assertTrue(GuestMode.active.value)
    }

    @Test fun micOpensTheVoiceScreenWhichListens() {
        val nav = show(HubScreen.HOME, HubSettings.Values(voiceOn = true))
        compose.onNodeWithTag("voice_mic").performClick()
        compose.waitForIdle()
        assertEquals(HubScreen.VOICE, nav.current.value)
        assertEquals(VoiceState.Listening, fakes.voice.state.value)
        compose.onNodeWithTag("hub_back").performClick()
        compose.waitForIdle()
        assertEquals(VoiceState.Idle, fakes.voice.state.value) // leaving while listening cancels
    }

    @Test fun micHiddenWhenVoiceIsOff() {
        show(HubScreen.HOME, HubSettings.Values(voiceOn = false))
        compose.onNodeWithTag("voice_mic").assertDoesNotExist()
    }

    @Test fun questionButtonsAnswer() {
        val voice = RecordingVoice()
        HubServices.voice = voice
        show(HubScreen.VOICE)
        voice.flow.value = VoiceState.Confirm("رد بتمام", "أبعت لـأحمد «تمام»؟")
        compose.waitForIdle()
        compose.onNodeWithTag("voice_yes").performClick()
        assertEquals(listOf(true), voice.answers)
        voice.flow.value = VoiceState.Confirm("رد بتمام", "أبعت لـأحمد «تمام»؟")
        compose.waitForIdle()
        compose.onNodeWithTag("voice_no").performClick()
        assertEquals(listOf(true, false), voice.answers)
    }

    @Test fun messagesListAndQuickReply() {
        fakes.messages.list.value = Ws8Samples.inbox(fakes)
        show(HubScreen.MESSAGES)
        compose.onAllNodesWithTag("msg_row").assertCountEquals(3)
        compose.onAllNodesWithTag("msg_quick_reply")[0].performClick()
        compose.waitForIdle()
        compose.onNodeWithTag("msg_note").assertExists()
    }

    @Test fun messagesBadgeOnHome() {
        show(HubScreen.HOME)
        compose.onNodeWithTag("msg_badge").assertDoesNotExist()
        fakes.messages.list.value = Ws8Samples.inbox(fakes)
        compose.waitForIdle()
        compose.onNodeWithTag("msg_badge").assertTextContains("3")
    }

    private class RecordingVoice : VoiceSource {
        val flow = MutableStateFlow<VoiceState>(VoiceState.Idle)
        val answers = mutableListOf<Boolean>()
        override val state: StateFlow<VoiceState> = flow
        override val level: StateFlow<Float> = MutableStateFlow(0f)
        override fun listen() { flow.value = VoiceState.Listening }
        override fun answer(yes: Boolean) { answers += yes }
        override fun cancel() { flow.value = VoiceState.Idle }
    }
}
