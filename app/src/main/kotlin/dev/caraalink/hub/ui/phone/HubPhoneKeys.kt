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

    /**
     * Adhan voice per prayer (PLAN 8 #9): key = [ADHAN_PREFIX] + one of [ADHAN_PRAYERS], value one of
     * [ADHAN_REFAAT], [ADHAN_MENSHAWY], [ADHAN_BEEP], [ADHAN_OFF]. Fajr and Maghrib default to Menshawy, the rest to Refaat.
     */
    const val ADHAN_PREFIX = "hub_adhan_"
    val ADHAN_PRAYERS = listOf("fajr", "dhuhr", "asr", "maghrib", "isha")
    const val ADHAN_REFAAT = "refaat"
    const val ADHAN_MENSHAWY = "menshawy"
    const val ADHAN_BEEP = "beep"
    const val ADHAN_OFF = "off"
    val ADHAN_VOICES = listOf(ADHAN_REFAAT, ADHAN_MENSHAWY, ADHAN_BEEP, ADHAN_OFF)
    /** Sheikh Sharawi's dua after the adhan (PLAN 8 #10). Boolean, default true. */
    const val ADHAN_DUA_AFTER = "hub_adhan_dua_after"
    /** Optional own recordings instead of the bundled res/raw ones: absolute path in filesDir/hub/, empty = bundled. */
    const val ADHAN_FILE_REFAAT = "hub_adhan_file_refaat"
    const val ADHAN_FILE_MENSHAWY = "hub_adhan_file_menshawy"
    const val ADHAN_DUA_FILE = "hub_adhan_dua_file"
    /** Bundled raw resource names (WS2 ships the audio; looked up by name so this compiles without them). */
    const val RAW_ADHAN_REFAAT = "hub_adhan_refaat"
    const val RAW_ADHAN_MENSHAWY = "hub_adhan_menshawy"
    const val RAW_ADHAN_DUA = "hub_adhan_dua_sharawi"

    /** File names inside filesDir/hub/. */
    const val FILE_WELCOME_LOGO = "welcome_logo"
    const val FILE_DUA_AUDIO = "dua_audio"
    const val FILE_WAITING_PHOTO = "waiting_photo"
    const val FILE_WELCOME_CAR = "welcome_car.mp4"
    const val FILE_ADHAN_REFAAT = "adhan_refaat"
    const val FILE_ADHAN_MENSHAWY = "adhan_menshawy"
    const val FILE_ADHAN_DUA = "adhan_dua"
}
