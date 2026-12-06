package dev.caraalink.hub.voice

import dev.caraalink.hub.core.VoiceSource
import dev.caraalink.hub.core.VoiceState
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/** One push-to-talk turn of the phone's speech recognizer; [dev.caraalink.hub.voice.android.AndroidSpeechInput] in the app. */
interface SpeechInput {
    interface Listener {
        fun onLevel(level: Float)
        fun onPartial(text: String)
        /** Best guesses, most likely first. */
        fun onResults(alternatives: List<String>)
        fun onError(error: Error)
    }

    enum class Error { NO_MATCH, NO_PERMISSION, OFFLINE, BUSY, UNAVAILABLE }

    fun start(listener: Listener)
    fun stop()
}

/** Text to speech for the answers; [dev.caraalink.hub.voice.android.AndroidSpeaker] in the app. */
interface Speaker {
    fun say(text: String)
    fun stop()
}

/**
 * The voice assistant (FEATURES-v3 F11): push to talk, match with [IntentMatcher], act with [CommandRouter],
 * show and speak the answer. A risky action waits in [VoiceState.Confirm] for yes / no (spoken on the next turn,
 * or [answer] from the on-screen buttons). Everything runs on [scope]'s dispatcher (main in the app).
 */
class VoiceAssistant(
    private val input: SpeechInput,
    private val speaker: Speaker,
    private val router: CommandRouter,
    private val scope: CoroutineScope,
    private val speak: () -> Boolean = { true },
) : VoiceSource {

    private val _state = MutableStateFlow<VoiceState>(VoiceState.Idle)
    override val state: StateFlow<VoiceState> = _state.asStateFlow()

    private val _level = MutableStateFlow(0f)
    override val level: StateFlow<Float> = _level.asStateFlow()

    private val _after = MutableStateFlow<VoiceOutcome.After?>(null)
    /** Where the car screen should go once the answer has been shown; the voice screen consumes it. */
    val after: StateFlow<VoiceOutcome.After?> = _after.asStateFlow()

    private var pending: VoiceOutcome.Ask? = null
    private var work: Job? = null

    override fun listen() {
        if (_state.value == VoiceState.Listening) return
        speaker.stop()
        work?.cancel()
        _after.value = null
        _state.value = VoiceState.Listening
        input.start(object : SpeechInput.Listener {
            override fun onLevel(level: Float) { _level.value = level.coerceIn(0f, 1f) }
            override fun onPartial(text: String) {
                if (text.isNotBlank() && isListening()) _state.value = VoiceState.Heard(text, final = false)
            }
            override fun onResults(alternatives: List<String>) {
                _level.value = 0f
                if (isListening()) handle(alternatives)
            }
            override fun onError(error: SpeechInput.Error) {
                _level.value = 0f
                if (isListening()) fail(error)
            }
        })
    }

    /** Runs [text] as if it were heard: the suggestion chips and tests use it. */
    fun runText(text: String) {
        input.stop()
        handle(listOf(text))
    }

    override fun answer(yes: Boolean) {
        val ask = pending ?: return
        pending = null
        input.stop()
        if (yes) perform(ask.question) { ask.onYes() } else finish(ask.question, VoiceOutcome.Say("ماشي، مبعتش."))
    }

    override fun cancel() {
        input.stop()
        speaker.stop()
        work?.cancel()
        pending = null
        _level.value = 0f
        _after.value = null
        _state.value = VoiceState.Idle
    }

    /** Reads [text] aloud (a message on the driving-mode screen), stopping whatever was being said. */
    fun speak(text: String) {
        speaker.stop()
        speaker.say(text)
    }

    /** The voice screen calls this once it has acted on [after]. */
    fun consumeAfter() { _after.value = null }

    private fun isListening() = _state.value == VoiceState.Listening || _state.value is VoiceState.Heard

    private fun handle(alternatives: List<String>) {
        val heard = alternatives.firstOrNull { it.isNotBlank() }?.trim()
        if (heard == null) return fail(SpeechInput.Error.NO_MATCH)
        // Recognizers often put the right words second: take the first guess that is a command.
        val (text, cmd) = alternatives.asSequence().filter { it.isNotBlank() }
            .map { it.trim() to IntentMatcher.match(it) }
            .firstOrNull { it.second !is VoiceCommand.Unknown } ?: (heard to IntentMatcher.match(heard))
        _state.value = VoiceState.Heard(text, final = true)
        val ask = pending
        if (ask != null) {
            pending = null
            when (cmd) {
                VoiceCommand.Yes -> return perform(text) { ask.onYes() }
                VoiceCommand.No, VoiceCommand.Cancel -> return finish(text, VoiceOutcome.Say("ماشي، مبعتش."))
                else -> Unit // a new command replaces the question
            }
        }
        perform(text) { router.run(cmd) }
    }

    private fun perform(heard: String, block: suspend () -> VoiceOutcome) {
        work?.cancel()
        work = scope.launch {
            val outcome = runCatching { block() }.getOrElse { VoiceOutcome.Say("حصلت مشكلة، جرّب تاني.") }
            finish(heard, outcome)
        }
    }

    private fun finish(heard: String, outcome: VoiceOutcome) {
        when (outcome) {
            is VoiceOutcome.Say -> {
                _state.value = VoiceState.Done(heard, outcome.text)
                _after.value = outcome.then
                if (speak()) speaker.say(outcome.text)
            }
            is VoiceOutcome.Ask -> {
                pending = outcome
                _state.value = VoiceState.Confirm(heard, outcome.question)
                if (speak()) speaker.say(outcome.question)
            }
            VoiceOutcome.Quiet -> cancel()
        }
    }

    private fun fail(error: SpeechInput.Error) {
        _state.value = VoiceState.Failed(
            when (error) {
                SpeechInput.Error.NO_MATCH -> VoicePhrases.NOT_HEARD
                SpeechInput.Error.NO_PERMISSION -> VoicePhrases.NO_PERMISSION
                SpeechInput.Error.OFFLINE -> VoicePhrases.OFFLINE
                SpeechInput.Error.BUSY -> VoicePhrases.BUSY
                SpeechInput.Error.UNAVAILABLE -> VoicePhrases.UNAVAILABLE
            },
        )
    }
}
