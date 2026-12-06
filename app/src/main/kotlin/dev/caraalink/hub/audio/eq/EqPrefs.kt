package dev.caraalink.hub.audio.eq

import android.content.SharedPreferences

/** Where [EqSettings] lives in the app's default SharedPreferences. Car and phone both edit it; changes apply live. */
object EqPrefs {
    const val ON = "hub_eq_on"
    const val PRESET = "hub_eq_preset"
    /** Ten comma-separated whole dB values. */
    const val BANDS = "hub_eq_bands"
    const val BASS = "hub_eq_bass"
    const val LOUD = "hub_eq_loud"
    const val SURROUND = "hub_eq_surr"
    const val SPEED_VOLUME = "hub_eq_speed_vol"
    /** -100..100, positive = right. */
    const val BALANCE = "hub_eq_balance"

    val KEYS = setOf(ON, PRESET, BANDS, BASS, LOUD, SURROUND, SPEED_VOLUME, BALANCE)

    fun read(p: SharedPreferences): EqSettings {
        val d = EqSettings()
        val preset = p.getString(PRESET, null) ?: d.preset
        val bands = EqSettings.bandsFromCsv(p.getString(BANDS, null))
            ?: EqPreset.of(preset)?.gains ?: d.bands
        return EqSettings(
            on = p.getBoolean(ON, d.on),
            preset = preset,
            bands = bands,
            bass = p.getInt(BASS, d.bass),
            loudness = p.getInt(LOUD, d.loudness),
            surround = p.getInt(SURROUND, d.surround),
            speedVolume = p.getBoolean(SPEED_VOLUME, d.speedVolume),
            balance = p.getInt(BALANCE, d.balance),
        ).normalized()
    }

    fun write(p: SharedPreferences, s: EqSettings) {
        val n = s.normalized()
        p.edit()
            .putBoolean(ON, n.on)
            .putString(PRESET, n.preset)
            .putString(BANDS, EqSettings.bandsToCsv(n.bands))
            .putInt(BASS, n.bass)
            .putInt(LOUD, n.loudness)
            .putInt(SURROUND, n.surround)
            .putBoolean(SPEED_VOLUME, n.speedVolume)
            .putInt(BALANCE, n.balance)
            .apply()
    }
}
