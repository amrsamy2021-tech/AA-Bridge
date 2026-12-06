package dev.caraalink.hub.voice

import dev.caraalink.hub.core.Msg
import dev.caraalink.hub.core.VoiceState
import dev.caraalink.hub.core.fakes.HubFakes
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class VoiceAssistantTest {

    private class FakeInput : SpeechInput {
        var listener: SpeechInput.Listener? = null
        var stops = 0
        override fun start(listener: SpeechInput.Listener) { this.listener = listener }
        override fun stop() { stops++ }
        fun hear(vararg alternatives: String) = listener!!.onResults(alternatives.toList())
    }

    private class FakeSpeaker : Speaker {
        val said = mutableListOf<String>()
        override fun say(text: String) { said += text }
        override fun stop() {}
    }

    private val fakes = HubFakes.fixed()
    private val input = FakeInput()
    private val speaker = FakeSpeaker()

    private fun assistant(scope: kotlinx.coroutines.CoroutineScope) = VoiceAssistant(
        input, speaker,
        CommandRouter(
            CommandRouter.Services(fakes.drive, fakes.media, fakes.prayer, fakes.fuel, fakes.parking, fakes.messages, fakes.road, fakes.hazards),
            FakeVoiceActions(), fakes.clock,
        ),
        scope,
    )

    @Test fun listensMatchesAndSpeaks() = runTest(UnconfinedTestDispatcher()) {
        val a = assistant(this)
        a.listen()
        assertEquals(VoiceState.Listening, a.state.value)
        input.listener!!.onPartial("فين")
        assertEquals(VoiceState.Heard("فين", final = false), a.state.value)
        input.hear("فين ركنت")
        val done = a.state.value as VoiceState.Done
        assertEquals("فين ركنت", done.heard)
        assertEquals(done.reply, speaker.said.last())
    }

    @Test fun takesTheFirstAlternativeThatIsACommand() = runTest(UnconfinedTestDispatcher()) {
        val a = assistant(this)
        a.listen()
        input.hear("فين ركبت", "فين ركنت")
        assertEquals("فين ركنت", (a.state.value as VoiceState.Done).heard)
    }

    @Test fun replyWaitsForYes() = runTest(UnconfinedTestDispatcher()) {
        fakes.messages.list.value = listOf(Msg("k1", "whatsapp", "أحمد", "انت فين؟", 0, false, true, false))
        val a = assistant(this)
        a.listen(); input.hear("رد بأنا سايق")
        assertTrue(a.state.value is VoiceState.Confirm)
        a.listen(); input.hear("ابعت")
        assertEquals("اتبعتت لـأحمد.", (a.state.value as VoiceState.Done).reply)
    }

    @Test fun replyCancelledByNoOrByTheButton() = runTest(UnconfinedTestDispatcher()) {
        fakes.messages.list.value = listOf(Msg("k1", "whatsapp", "أحمد", "انت فين؟", 0, false, true, false))
        val a = assistant(this)
        a.listen(); input.hear("رد بأنا سايق")
        a.listen(); input.hear("لأ")
        assertEquals("ماشي، مبعتش.", (a.state.value as VoiceState.Done).reply)
        a.listen(); input.hear("رد بتمام")
        a.answer(yes = false)
        assertEquals("ماشي، مبعتش.", (a.state.value as VoiceState.Done).reply)
    }

    @Test fun errorsBecomeArabicReasons() = runTest(UnconfinedTestDispatcher()) {
        val a = assistant(this)
        a.listen()
        input.listener!!.onError(SpeechInput.Error.NO_PERMISSION)
        assertEquals(VoiceState.Failed(VoicePhrases.NO_PERMISSION), a.state.value)
    }

    @Test fun cancelReturnsToIdle() = runTest(UnconfinedTestDispatcher()) {
        val a = assistant(this)
        a.listen(); a.cancel()
        assertEquals(VoiceState.Idle, a.state.value)
        input.hear("فين ركنت") // a late result after cancel is ignored
        assertEquals(VoiceState.Idle, a.state.value)
    }
}
