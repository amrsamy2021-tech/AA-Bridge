package dev.caraalink.hub.core

import android.content.SharedPreferences

/**
 * Hub preference keys and typed reads, stored in the app's default SharedPreferences next to the
 * v1.3.0 settings (see res/xml/root_preferences.xml, "Hub" category). AppSettings exposes these too.
 */
object HubSettings {
    const val HUB_ENABLED = "hub_enabled"
    const val START_ON_CONNECT = "hub_start_on_connect"
    const val THEME = "hub_theme"
    const val OWNER_NAME = "hub_owner_name"
    const val SPEED_LIMIT_KMH = "speed_limit_kmh"
    const val SPEED_ALERT_SOUND = "speed_alert_sound"
    const val AA_LAYOUT = "aa_layout"
    const val ADHAN_ENABLED = "adhan_enabled"
    const val PRAYER_METHOD = "prayer_method"
    const val HIJRI_OFFSET_DAYS = "hijri_offset_days"
    const val FUEL_PRICE_EGP_PER_L = "fuel_price_egp_per_l"
    const val VIDEO_PARKED_ONLY = "video_parked_only"

    // Smart day (v3 wave 1, FEATURES-v3 F1-F4).
    const val THEME_MODE = "hub_theme_mode"
    const val RAMADAN_THEME = "hub_ramadan_theme"
    const val NIGHT_DIM_PERCENT = "hub_night_dim_percent"
    const val ADHKAR_ON = "hub_adhkar_on"
    const val WELCOME_SMART = "hub_welcome_smart"
    const val PARK_METER_WARN_MIN = "hub_park_meter_warn_min"

    /** Day/night look: [AUTO] follows sunrise and Maghrib from the prayer times. */
    enum class ThemeMode(val key: String) { AUTO("auto"), DAY("day"), NIGHT("night") }

    enum class AaLayout(val key: String) { FULL_BAR("full_bar"), SPLIT("split"), PLAIN("plain") }

    data class Values(
        val hubEnabled: Boolean = true,
        val startOnConnect: Boolean = true,
        val theme: Int = 0,
        val ownerName: String = "",
        val speedLimitKmh: Int = 90,
        val speedAlertSound: Boolean = true,
        val aaLayout: AaLayout = AaLayout.FULL_BAR,
        val adhanEnabled: Boolean = false,
        val prayerMethod: String = "egypt",
        val hijriOffsetDays: Int = 0,
        val fuelPriceEgpPerL: Float = 17.25f,
        val themeMode: ThemeMode = ThemeMode.AUTO,
        val ramadanTheme: Boolean = true,
        /** Extra darkening of the whole car screen at night, 0..50 %. */
        val nightDimPercent: Int = 15,
        val adhkarOn: Boolean = true,
        val welcomeSmart: Boolean = true,
        val parkMeterWarnMin: Int = 10,
    ) {
        /** Video plays only while parked. Fixed, not a setting anyone can turn off. */
        val videoParkedOnly: Boolean get() = true
    }

    private val DEFAULTS = Values()

    // Numbers are kept as strings, like the v1.3.0 EditText/List preferences.
    fun read(p: SharedPreferences): Values = Values(
        hubEnabled = p.getBoolean(HUB_ENABLED, DEFAULTS.hubEnabled),
        startOnConnect = p.getBoolean(START_ON_CONNECT, DEFAULTS.startOnConnect),
        theme = p.getString(THEME, null)?.toIntOrNull()?.coerceIn(0, 2) ?: DEFAULTS.theme,
        ownerName = p.getString(OWNER_NAME, null)?.trim().orEmpty(),
        speedLimitKmh = p.getString(SPEED_LIMIT_KMH, null)?.toIntOrNull()?.coerceIn(20, 220) ?: DEFAULTS.speedLimitKmh,
        speedAlertSound = p.getBoolean(SPEED_ALERT_SOUND, DEFAULTS.speedAlertSound),
        aaLayout = AaLayout.entries.firstOrNull { it.key == p.getString(AA_LAYOUT, null) } ?: DEFAULTS.aaLayout,
        adhanEnabled = p.getBoolean(ADHAN_ENABLED, DEFAULTS.adhanEnabled),
        prayerMethod = p.getString(PRAYER_METHOD, null) ?: DEFAULTS.prayerMethod,
        hijriOffsetDays = p.getString(HIJRI_OFFSET_DAYS, null)?.toIntOrNull()?.coerceIn(-2, 2) ?: DEFAULTS.hijriOffsetDays,
        fuelPriceEgpPerL = p.getString(FUEL_PRICE_EGP_PER_L, null)?.toFloatOrNull() ?: DEFAULTS.fuelPriceEgpPerL,
        themeMode = ThemeMode.entries.firstOrNull { it.key == p.getString(THEME_MODE, null) } ?: DEFAULTS.themeMode,
        ramadanTheme = p.getBoolean(RAMADAN_THEME, DEFAULTS.ramadanTheme),
        nightDimPercent = p.getInt(NIGHT_DIM_PERCENT, DEFAULTS.nightDimPercent).coerceIn(0, 50),
        adhkarOn = p.getBoolean(ADHKAR_ON, DEFAULTS.adhkarOn),
        welcomeSmart = p.getBoolean(WELCOME_SMART, DEFAULTS.welcomeSmart),
        parkMeterWarnMin = p.getInt(PARK_METER_WARN_MIN, DEFAULTS.parkMeterWarnMin).coerceIn(0, 60),
    )
}
