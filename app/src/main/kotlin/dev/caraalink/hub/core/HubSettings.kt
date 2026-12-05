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
    )
}
