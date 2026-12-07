package dev.caraalink.hub.ui.phone

import android.content.Context
import android.content.SharedPreferences
import android.net.Uri
import dev.caraalink.hub.core.HubSettings
import dev.caraalink.hub.ui.fuel.FuelGrade
import dev.caraalink.hub.ui.fuel.Refuel
import dev.caraalink.hub.ui.speedo.GaugeNight
import dev.caraalink.hub.ui.speedo.SpeedoStyle
import java.io.File
import java.util.Locale

/**
 * Writes the Hub settings from the phone. Formats match [HubSettings.read] exactly
 * (numbers as strings, like the v1.3.0 EditText/List preferences), so the Hub reads back what was written.
 */
class HubSettingsStore(private val p: SharedPreferences) {

    fun read(): HubSettings.Values = HubSettings.read(p)

    fun setEnabled(on: Boolean) = p.edit().putBoolean(HubSettings.HUB_ENABLED, on).apply()
    fun setTheme(index: Int) = p.edit().putString(HubSettings.THEME, index.coerceIn(0, 2).toString()).apply()
    fun setOwnerName(name: String) = p.edit().putString(HubSettings.OWNER_NAME, name.trim().take(MAX_NAME)).apply()
    fun setSpeedLimit(kmh: Int) = p.edit().putString(HubSettings.SPEED_LIMIT_KMH, kmh.coerceIn(20, 220).toString()).apply()
    fun setAlertSound(on: Boolean) = p.edit().putBoolean(HubSettings.SPEED_ALERT_SOUND, on).apply()
    fun setAaLayout(layout: HubSettings.AaLayout) = p.edit().putString(HubSettings.AA_LAYOUT, layout.key).apply()
    fun setAdhan(on: Boolean) = p.edit().putBoolean(HubSettings.ADHAN_ENABLED, on).apply()
    fun setHijriOffset(days: Int) = p.edit().putString(HubSettings.HIJRI_OFFSET_DAYS, days.coerceIn(-2, 2).toString()).apply()
    fun setFuelPrice(egpPerL: Float) =
        p.edit().putString(HubSettings.FUEL_PRICE_EGP_PER_L, String.format(Locale.US, "%.2f", egpPerL.coerceIn(1f, 100f))).apply()

    // Smart day (FEATURES-v3 wave 1).
    fun setThemeMode(mode: HubSettings.ThemeMode) = p.edit().putString(HubSettings.THEME_MODE, mode.key).apply()
    fun setRamadanTheme(on: Boolean) = p.edit().putBoolean(HubSettings.RAMADAN_THEME, on).apply()
    fun setDayLight(on: Boolean) = p.edit().putBoolean(HubSettings.DAY_LIGHT, on).apply()
    fun setNightDim(percent: Int) = p.edit().putInt(HubSettings.NIGHT_DIM_PERCENT, percent.coerceIn(0, 50)).apply()
    fun setAdhkar(on: Boolean) = p.edit().putBoolean(HubSettings.ADHKAR_ON, on).apply()
    fun setWelcomeSmart(on: Boolean) = p.edit().putBoolean(HubSettings.WELCOME_SMART, on).apply()
    fun setParkMeterWarn(min: Int) = p.edit().putInt(HubSettings.PARK_METER_WARN_MIN, min.coerceIn(0, 60)).apply()

    // Keys agreed with WS2 (Ws2Prefs mirrors the same strings).
    fun welcomeLogo(): String = p.getString(HubPhoneKeys.WELCOME_LOGO, null).orEmpty()
    fun setWelcomeLogo(path: String?) = p.edit().putString(HubPhoneKeys.WELCOME_LOGO, path.orEmpty()).apply()
    fun waitingPhoto(): String = p.getString(HubPhoneKeys.WAITING_PHOTO, null).orEmpty()
    fun setWaitingPhoto(path: String?) = p.edit().putString(HubPhoneKeys.WAITING_PHOTO, path.orEmpty()).apply()
    fun duaVoice(): Boolean = p.getBoolean(HubPhoneKeys.DUA_VOICE, true)
    fun setDuaVoice(on: Boolean) = p.edit().putBoolean(HubPhoneKeys.DUA_VOICE, on).apply()
    fun duaSource(): String = p.getString(HubPhoneKeys.DUA_SOURCE, null)?.takeIf { it.isNotEmpty() } ?: HubPhoneKeys.DUA_SOURCE_BUNDLED
    fun setDuaBundled() = p.edit().putString(HubPhoneKeys.DUA_SOURCE, HubPhoneKeys.DUA_SOURCE_BUNDLED).apply()
    fun setDuaTts() = p.edit().putString(HubPhoneKeys.DUA_SOURCE, HubPhoneKeys.DUA_SOURCE_TTS).apply()
    fun setDuaFile(path: String) = p.edit().putString(HubPhoneKeys.DUA_SOURCE, HubPhoneKeys.DUA_SOURCE_FILE_PREFIX + path).apply()
    /** Path of the user's recording, or null when the phone voice is used. */
    fun duaFile(): String? = duaSource().takeIf { it.startsWith(HubPhoneKeys.DUA_SOURCE_FILE_PREFIX) }
        ?.removePrefix(HubPhoneKeys.DUA_SOURCE_FILE_PREFIX)?.takeIf { it.isNotEmpty() }

    fun welcomeCar(): String = p.getString(HubPhoneKeys.WELCOME_CAR, null).orEmpty()
    fun setWelcomeCar(path: String?) = p.edit().putString(HubPhoneKeys.WELCOME_CAR, path.orEmpty()).apply()
    fun duaTrimStartMs(): Long = p.getLong(HubPhoneKeys.DUA_TRIM_START, 0L)
    fun duaTrimEndMs(): Long = p.getLong(HubPhoneKeys.DUA_TRIM_END, 0L)
    /** Start and end in ms (0 = from the start / to the end). An end at or before the start is stored as 0. */
    fun setDuaTrim(startMs: Long, endMs: Long) {
        val s = startMs.coerceAtLeast(0L)
        val e = if (endMs > s) endMs else 0L
        p.edit().putLong(HubPhoneKeys.DUA_TRIM_START, s).putLong(HubPhoneKeys.DUA_TRIM_END, e).apply()
    }

    // Big speedometer style (PLAN 8 #12).
    fun speedoStyle(): SpeedoStyle = SpeedoStyle.of(p.getString(SpeedoStyle.PREF, null))
    fun setSpeedoStyle(style: SpeedoStyle) = p.edit().putString(SpeedoStyle.PREF, style.key).apply()

    /** Face brightness from Maghrib to Fajr (0.4..1 in 0.05 steps, default 0.75; 1 = never dim). */
    fun gaugeNightDim(): Float = GaugeNight.clamp(p.getFloat(GaugeNight.PREF, GaugeNight.DEFAULT))
    fun setGaugeNightDim(v: Float) = p.edit().putFloat(GaugeNight.PREF, GaugeNight.clamp(v)).apply()

    // Fuel grades (PLAN 8 #11): price per litre of 92 and 95.
    fun fuelPrice(g: FuelGrade): Float = Refuel.price(p, g)
    fun setFuelPrice(g: FuelGrade, egpPerL: Float) = Refuel.setPrice(p, g, egpPerL)

    // Adhan per prayer (PLAN 8 #9-10), keys agreed with WS2.
    fun adhanVoice(prayer: String): String =
        p.getString(HubPhoneKeys.ADHAN_PREFIX + prayer, null)?.takeIf { it in HubPhoneKeys.ADHAN_VOICES } ?: defaultAdhan(prayer)
    fun setAdhanVoice(prayer: String, voice: String) {
        require(prayer in HubPhoneKeys.ADHAN_PRAYERS && voice in HubPhoneKeys.ADHAN_VOICES)
        p.edit().putString(HubPhoneKeys.ADHAN_PREFIX + prayer, voice).apply()
    }
    fun adhanDuaAfter(): Boolean = p.getBoolean(HubPhoneKeys.ADHAN_DUA_AFTER, true)
    fun setAdhanDuaAfter(on: Boolean) = p.edit().putBoolean(HubPhoneKeys.ADHAN_DUA_AFTER, on).apply()
    /** Own-file override for an adhan key ([HubPhoneKeys.ADHAN_FILE_REFAAT] etc.); empty = bundled. */
    fun adhanFile(key: String): String = p.getString(key, null).orEmpty()
    fun setAdhanFile(key: String, path: String?) = p.edit().putString(key, path.orEmpty()).apply()

    companion object {
        /** Fajr and Maghrib default to Menshawy, the other prayers to Refaat. */
        fun defaultAdhan(prayer: String): String =
            if (prayer == "fajr" || prayer == "maghrib") HubPhoneKeys.ADHAN_MENSHAWY else HubPhoneKeys.ADHAN_REFAAT

        const val MAX_NAME = 24
        private const val MAX_BYTES = 80L * 1024 * 1024 // a 1080p 8 s turntable MP4 fits

        /** Copies a picked file into filesDir/hub/[name] and returns its absolute path, or null if it can't be read. */
        fun copyIn(context: Context, uri: Uri, name: String): String? = runCatching {
            val dir = File(context.filesDir, "hub").apply { mkdirs() }
            val tmp = File(dir, "$name.tmp")
            context.contentResolver.openInputStream(uri)?.use { input ->
                tmp.outputStream().use { out ->
                    val buf = ByteArray(64 * 1024)
                    var total = 0L
                    while (true) {
                        val n = input.read(buf)
                        if (n < 0) break
                        total += n
                        check(total <= MAX_BYTES) { "too big" }
                        out.write(buf, 0, n)
                    }
                }
            } ?: return null
            val dest = File(dir, name)
            dest.delete()
            check(tmp.renameTo(dest))
            dest.absolutePath
        }.getOrNull()

        fun deleteCopy(context: Context, name: String) {
            File(File(context.filesDir, "hub"), name).delete()
        }
    }
}
