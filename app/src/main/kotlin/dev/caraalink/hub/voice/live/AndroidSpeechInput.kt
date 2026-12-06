package dev.caraalink.hub.voice.live

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import androidx.core.content.ContextCompat
import dev.caraalink.diagnostics.DiagnosticLogger
import dev.caraalink.hub.voice.SpeechInput

/**
 * The phone's own speech recognizer in Egyptian Arabic (ar-EG), one turn per [start]. Prefers the on-device
 * recognizer (Android 12+, no network, nothing leaves the phone); when it has no Arabic it falls back once to
 * the regular recognizer with EXTRA_PREFER_OFFLINE, which works offline after Google's Arabic pack is downloaded.
 * The mic is held only while listening, so Android Auto's own assistant keeps it otherwise.
 */
class AndroidSpeechInput(context: Context) : SpeechInput {

    private val context = context.applicationContext
    private val main = Handler(Looper.getMainLooper())
    private val logger by lazy { DiagnosticLogger(this.context, "hub-voice") }
    private var recognizer: SpeechRecognizer? = null
    /** Set to false after the on-device recognizer said it has no Arabic: then always the regular one. */
    private var onDeviceWorks = true

    override fun start(listener: SpeechInput.Listener) {
        main.post { begin(listener, mayFallBack = true) }
    }

    override fun stop() {
        main.post { release() }
    }

    private fun begin(listener: SpeechInput.Listener, mayFallBack: Boolean) {
        release()
        if (ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
            return listener.onError(SpeechInput.Error.NO_PERMISSION)
        }
        val onDevice = onDeviceWorks && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S &&
            SpeechRecognizer.isOnDeviceRecognitionAvailable(context)
        val r = when {
            onDevice -> SpeechRecognizer.createOnDeviceSpeechRecognizer(context)
            SpeechRecognizer.isRecognitionAvailable(context) -> SpeechRecognizer.createSpeechRecognizer(context)
            else -> return listener.onError(SpeechInput.Error.UNAVAILABLE)
        }
        recognizer = r
        r.setRecognitionListener(Bridge(listener, onDevice, mayFallBack))
        r.startListening(intent())
        logger.log("listen: onDevice=$onDevice")
    }

    private fun release() {
        recognizer?.let { r ->
            runCatching { r.cancel() }
            runCatching { r.destroy() }
        }
        recognizer = null
    }

    private fun intent() = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
        putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
        putExtra(RecognizerIntent.EXTRA_LANGUAGE, LANGUAGE)
        putExtra(RecognizerIntent.EXTRA_LANGUAGE_PREFERENCE, LANGUAGE)
        putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
        putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 5)
        putExtra(RecognizerIntent.EXTRA_PREFER_OFFLINE, true)
        putExtra(RecognizerIntent.EXTRA_CALLING_PACKAGE, context.packageName)
    }

    private inner class Bridge(
        private val out: SpeechInput.Listener,
        private val onDevice: Boolean,
        private val mayFallBack: Boolean,
    ) : RecognitionListener {
        override fun onRmsChanged(rmsdB: Float) = out.onLevel(((rmsdB + 2f) / 12f).coerceIn(0f, 1f))
        override fun onPartialResults(partialResults: Bundle?) {
            texts(partialResults).firstOrNull()?.let(out::onPartial)
        }
        override fun onResults(results: Bundle?) {
            release()
            val all = texts(results)
            logger.log("heard: ${all.size} alternatives")
            if (all.isEmpty()) out.onError(SpeechInput.Error.NO_MATCH) else out.onResults(all)
        }
        override fun onError(error: Int) {
            logger.log("recognizer error $error (onDevice=$onDevice)")
            release()
            if (onDevice && mayFallBack && error in LANGUAGE_ERRORS) {
                onDeviceWorks = false
                return begin(out, mayFallBack = false)
            }
            errorOf(error)?.let(out::onError)
        }
        override fun onReadyForSpeech(params: Bundle?) = Unit
        override fun onBeginningOfSpeech() = Unit
        override fun onBufferReceived(buffer: ByteArray?) = Unit
        override fun onEndOfSpeech() = out.onLevel(0f)
        override fun onEvent(eventType: Int, params: Bundle?) = Unit
    }

    private fun texts(b: Bundle?): List<String> =
        b?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION).orEmpty().filter { it.isNotBlank() }

    private companion object {
        const val LANGUAGE = "ar-EG"
        // SpeechRecognizer error codes, written out so the API 31 ones need no version check.
        const val ERROR_NETWORK_TIMEOUT = 1
        const val ERROR_NETWORK = 2
        const val ERROR_AUDIO = 3
        const val ERROR_SERVER = 4
        const val ERROR_CLIENT = 5
        const val ERROR_SPEECH_TIMEOUT = 6
        const val ERROR_NO_MATCH = 7
        const val ERROR_RECOGNIZER_BUSY = 8
        const val ERROR_INSUFFICIENT_PERMISSIONS = 9
        const val ERROR_SERVER_DISCONNECTED = 11
        const val ERROR_LANGUAGE_NOT_SUPPORTED = 12
        const val ERROR_LANGUAGE_UNAVAILABLE = 13
        val LANGUAGE_ERRORS = setOf(ERROR_LANGUAGE_NOT_SUPPORTED, ERROR_LANGUAGE_UNAVAILABLE, ERROR_SERVER, ERROR_CLIENT)

        /** Null for ERROR_CLIENT: that is our own cancel, not something to show. */
        fun errorOf(code: Int): SpeechInput.Error? = when (code) {
            ERROR_NO_MATCH, ERROR_SPEECH_TIMEOUT -> SpeechInput.Error.NO_MATCH
            ERROR_INSUFFICIENT_PERMISSIONS -> SpeechInput.Error.NO_PERMISSION
            ERROR_NETWORK, ERROR_NETWORK_TIMEOUT, ERROR_SERVER, ERROR_SERVER_DISCONNECTED,
            ERROR_LANGUAGE_NOT_SUPPORTED, ERROR_LANGUAGE_UNAVAILABLE -> SpeechInput.Error.OFFLINE
            ERROR_CLIENT -> null
            ERROR_AUDIO, ERROR_RECOGNIZER_BUSY -> SpeechInput.Error.BUSY
            else -> SpeechInput.Error.BUSY
        }
    }
}
