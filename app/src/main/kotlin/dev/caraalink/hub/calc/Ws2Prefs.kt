package dev.caraalink.hub.calc

import android.content.SharedPreferences

/**
 * Settings that landed with WS2 (PLAN §8 rows 1 and 3, Waiting photo). The phone UI (WS4) writes them
 * with the same key names (hub/ui/phone/HubPhoneKeys.kt); the car screens only read them.
 */
object Ws2Prefs {
    /** Absolute path of an image the user picked for the Welcome circle; empty = neutral car icon. */
    const val WELCOME_LOGO = "hub_welcome_logo"
    /** Speak the travel dua on Welcome. Default on. */
    const val DUA_VOICE = "hub_dua_voice"
    /** "tts" (Android Arabic text-to-speech, default) or "file:<absolute path>" to a recording. */
    const val DUA_SOURCE = "hub_dua_source"
    /** Absolute path of the Waiting screen photo; empty = theme background. */
    const val WAITING_PHOTO = "hub_waiting_photo"

    const val SOURCE_TTS = "tts"
    private const val FILE_PREFIX = "file:"

    data class Values(
        val welcomeLogo: String = "",
        val duaVoice: Boolean = true,
        val duaSource: String = SOURCE_TTS,
        val waitingPhoto: String = "",
    ) {
        /** The recording to play, or null for text-to-speech. */
        val duaFile: String? get() = duaSource.takeIf { it.startsWith(FILE_PREFIX) }?.removePrefix(FILE_PREFIX)?.takeIf { it.isNotBlank() }
    }

    fun read(p: SharedPreferences): Values = Values(
        welcomeLogo = p.getString(WELCOME_LOGO, null).orEmpty(),
        duaVoice = p.getBoolean(DUA_VOICE, true),
        duaSource = p.getString(DUA_SOURCE, null)?.takeIf { it.isNotBlank() } ?: SOURCE_TTS,
        waitingPhoto = p.getString(WAITING_PHOTO, null).orEmpty(),
    )
}
