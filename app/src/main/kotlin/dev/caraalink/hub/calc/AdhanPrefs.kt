package dev.caraalink.hub.calc

import android.content.SharedPreferences
import dev.caraalink.hub.core.PrayerName

/**
 * Adhan per prayer (PLAN §8 rows 9 and 10). Each of the five prayers picks its own voice; after the adhan,
 * Sheikh al-Sha'rawi's post-adhan dua can follow. The recordings ship in the app (res/raw/hub_adhan_*);
 * a file the user picks on the phone overrides each one. The master switch stays `adhan_enabled`.
 */
object AdhanPrefs {
    /** `hub_adhan_fajr` … `hub_adhan_isha` = one of [Voice.key]. */
    fun key(p: PrayerName): String = "hub_adhan_" + p.name.lowercase()
    const val FILE_REFAAT = "hub_adhan_file_refaat"
    const val FILE_MENSHAWY = "hub_adhan_file_menshawy"
    const val DUA_AFTER = "hub_adhan_dua_after"
    const val DUA_FILE = "hub_adhan_dua_file"

    enum class Voice(val key: String) {
        REFAAT("refaat"), MENSHAWY("menshawy"), BEEP("beep"), OFF("off");

        /** True for the two recorded voices (they get the dua after them). */
        val recorded: Boolean get() = this == REFAAT || this == MENSHAWY

        companion object {
            fun of(key: String?): Voice? = entries.firstOrNull { it.key == key?.trim() }
        }
    }

    /** The prayers that get an adhan, in day order. */
    val PRAYERS = listOf(PrayerName.FAJR, PrayerName.DHUHR, PrayerName.ASR, PrayerName.MAGHRIB, PrayerName.ISHA)

    /** Fajr and Maghrib Menshawy, the rest Refaat (row 9). Sunrise has no adhan. */
    fun defaultVoice(p: PrayerName): Voice = when (p) {
        PrayerName.FAJR, PrayerName.MAGHRIB -> Voice.MENSHAWY
        PrayerName.SUNRISE -> Voice.OFF
        else -> Voice.REFAAT
    }

    data class Values(
        val voices: Map<PrayerName, Voice> = PRAYERS.associateWith(::defaultVoice),
        /** Picked files; empty = the recording shipped in the app. */
        val fileRefaat: String = "",
        val fileMenshawy: String = "",
        val duaAfter: Boolean = true,
        val duaFile: String = "",
    ) {
        fun voice(p: PrayerName): Voice = voices[p] ?: defaultVoice(p)

        /** The user's file for a recorded voice, or "" for the shipped one. */
        fun fileFor(v: Voice): String = when (v) {
            Voice.REFAAT -> fileRefaat
            Voice.MENSHAWY -> fileMenshawy
            else -> ""
        }
    }

    fun read(p: SharedPreferences): Values = Values(
        voices = PRAYERS.associateWith { Voice.of(p.getString(key(it), null)) ?: defaultVoice(it) },
        fileRefaat = p.getString(FILE_REFAAT, null)?.trim().orEmpty(),
        fileMenshawy = p.getString(FILE_MENSHAWY, null)?.trim().orEmpty(),
        duaAfter = p.getBoolean(DUA_AFTER, true),
        duaFile = p.getString(DUA_FILE, null)?.trim().orEmpty(),
    )
}
