package dev.caraalink.hub.ui.phone

/**
 * Preference keys the phone settings write that are not in [dev.caraalink.hub.core.HubSettings] yet.
 * Files picked on the phone are copied into `filesDir/hub/` and the key holds the copy's absolute path,
 * so they keep working without a content:// permission. Empty or missing = not set.
 */
object HubPhoneKeys {
    /** Welcome screen emblem (PLAN 8 #1). Missing = neutral car icon. */
    const val WELCOME_LOGO = "hub_welcome_logo"
    /** Speak the travel dua on Welcome (PLAN 8 #3). Boolean, default true. */
    const val DUA_VOICE = "hub_dua_voice"
    /** "bundled" (default: the Saudia recording in res/raw), "tts", or "file:<absolute path>" of a recording the user picked. */
    const val DUA_SOURCE = "hub_dua_source"
    /** Same value as WS2's Ws2Prefs.SOURCE_BUNDLED. */
    const val DUA_SOURCE_BUNDLED = "bundled"
    const val DUA_SOURCE_TTS = "tts"
    const val DUA_SOURCE_FILE_PREFIX = "file:"
    /** Welcome turntable video (PLAN 8 #5): absolute path of an MP4; empty = no car stage. */
    const val WELCOME_CAR = "hub_welcome_car"
    /** Trim of a picked dua recording in ms (PLAN 8 #6); 0 or missing = from the start / to the end. Long. */
    const val DUA_TRIM_START = "hub_dua_trim_start"
    const val DUA_TRIM_END = "hub_dua_trim_end"
    /** Waiting-mode background photo. */
    const val WAITING_PHOTO = "hub_waiting_photo"
    /** Best 0-100 km/h time measured on the speedometer screen, in ms. */
    const val BEST_0_100_MS = "hub_best_0_100_ms"

    /** File names inside filesDir/hub/. */
    const val FILE_WELCOME_LOGO = "welcome_logo"
    const val FILE_DUA_AUDIO = "dua_audio"
    const val FILE_WAITING_PHOTO = "waiting_photo"
    const val FILE_WELCOME_CAR = "welcome_car.mp4"
}
