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
    /** "bundled" (the Saudia recording shipped in the app, default), "tts" (Android Arabic text-to-speech) or "file:<absolute path>". */
    const val DUA_SOURCE = "hub_dua_source"
    /** Absolute path of the Waiting screen photo; empty = theme background. */
    const val WAITING_PHOTO = "hub_waiting_photo"
    /** Absolute path of an MP4 of the car turning (PLAN §8 row 5); empty = no car stage on Welcome. */
    const val WELCOME_CAR = "hub_welcome_car"
    /** Where the dua recording starts and ends, in ms (PLAN §8 row 6). 0 / missing = from the start / to the end. */
    const val DUA_TRIM_START = "hub_dua_trim_start"
    const val DUA_TRIM_END = "hub_dua_trim_end"
    /**
     * When each of the 7 dua lines starts in the picked recording, in ms from the start of the file, as CSV
     * (PLAN §8 row 7), e.g. "400,12300,22300,28600,40500,50000,59400". Missing or bad = pace by line length.
     */
    const val DUA_LINE_MS = "hub_dua_line_ms"

    /** Line starts in the shipped Saudia recording (res/raw/hub_dua_saudia.mp3), timed by ear. */
    val SAUDIA_LINE_MS: List<Long> = listOf(400, 12_300, 22_300, 28_600, 40_500, 50_000, 59_400)

    const val SOURCE_TTS = "tts"
    const val SOURCE_BUNDLED = "bundled"
    private const val FILE_PREFIX = "file:"

    data class Values(
        val welcomeLogo: String = "",
        val duaVoice: Boolean = true,
        val duaSource: String = SOURCE_BUNDLED,
        val waitingPhoto: String = "",
        val welcomeCar: String = "",
        val duaTrimStartMs: Long = 0,
        /** 0 = play to the end. */
        val duaTrimEndMs: Long = 0,
        /** The user's line timing for a picked file; null = none. */
        val duaLineMs: List<Long>? = null,
    ) {
        /** True when the recording shipped in the app should play. */
        val duaBundled: Boolean get() = duaSource == SOURCE_BUNDLED
        /** The user's recording to play, or null for the bundled one / text-to-speech. */
        val duaFile: String? get() = duaSource.takeIf { it.startsWith(FILE_PREFIX) }?.removePrefix(FILE_PREFIX)?.takeIf { it.isNotBlank() }
        /** Line timing for what will play: the Saudia marks when bundled, the user's for a file, else null. */
        val lineStartsMs: List<Long>? get() = when {
            duaBundled -> SAUDIA_LINE_MS
            duaFile != null -> duaLineMs
            else -> null
        }
    }

    fun read(p: SharedPreferences): Values = Values(
        welcomeLogo = p.getString(WELCOME_LOGO, null).orEmpty(),
        duaVoice = p.getBoolean(DUA_VOICE, true),
        duaSource = p.getString(DUA_SOURCE, null)?.takeIf { it.isNotBlank() } ?: SOURCE_BUNDLED,
        waitingPhoto = p.getString(WAITING_PHOTO, null).orEmpty(),
        welcomeCar = p.getString(WELCOME_CAR, null).orEmpty(),
        duaTrimStartMs = ms(p, DUA_TRIM_START),
        duaTrimEndMs = ms(p, DUA_TRIM_END),
        duaLineMs = parseLineMs(p.getString(DUA_LINE_MS, null)),
    )

    /** "400, 12300, …" → 7 rising times in ms, else null. */
    fun parseLineMs(csv: String?): List<Long>? {
        val parts = csv?.split(',', ';', ' ')?.map { it.trim() }?.filter { it.isNotEmpty() } ?: return null
        val ms = parts.map { it.toDoubleOrNull()?.toLong() ?: return null }
        if (ms.size != Greeting.DUA_LINES.size || ms.any { it < 0 } || ms.zipWithNext().any { (a, b) -> b <= a }) return null
        return ms
    }

    /** Trim values may be stored as Int, Long, Float or text, whichever the phone UI used. Bad values = 0. */
    private fun ms(p: SharedPreferences, key: String): Long {
        val v = p.all[key]
        val n = when (v) {
            is Number -> v.toLong()
            is String -> v.trim().toDoubleOrNull()?.toLong()
            else -> null
        } ?: 0L
        return n.coerceAtLeast(0L)
    }
}
