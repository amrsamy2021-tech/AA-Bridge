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

    // ── FEATURES-v3 keys (WS0b). Each workstream reads its own; values live in [Values] below. ──
    // WS5 smart day
    const val THEME_MODE = "hub_theme_mode"
    const val RAMADAN_THEME = "hub_ramadan_theme"
    const val DAY_LIGHT = "hub_day_light"
    const val NIGHT_DIM_PERCENT = "hub_night_dim_percent"
    const val ADHKAR_ON = "hub_adhkar_on"
    const val WELCOME_SMART = "hub_welcome_smart"
    const val PARK_METER_WARN_MIN = "hub_park_meter_warn_min"
    // WS6 wallet / report / performance
    const val WALLET_ON = "hub_wallet_on"
    const val DOC_REMIND_DAYS = "hub_doc_remind_days"
    // WS7 road safety
    const val CAMERAS_ON = "hub_cameras_on"
    /** Car test 4: false = the over-speed warning keeps to [SPEED_LIMIT_KMH] even where the road has its own limit. */
    const val SPEED_LIMIT_FROM_ROAD = "hub_speed_limit_road"
    const val CAMERA_WARN_M = "hub_camera_warn_m"
    const val BUMPS_ON = "hub_bumps_on"
    const val FATIGUE_ON = "hub_fatigue_on"
    const val ROAD_AUTO_REFRESH = "hub_road_auto_refresh"
    // WS8 voice / messages / guest
    const val VOICE_ON = "hub_voice_on"
    const val AUTOREPLY_ON = "hub_autoreply_on"
    const val AUTOREPLY_TEXT = "hub_autoreply_text"
    const val AUTOREPLY_ALLOW = "hub_autoreply_allow"
    const val GUEST_ON = "hub_guest_on"
    const val GUEST_PIN_HASH = "hub_guest_pin_hash"
    // WS9 travel
    const val TRAVEL_AUTO_KM = "hub_travel_auto_km"
    // WS10 dashcam
    const val DASHCAM_ON = "hub_dashcam_on"
    const val DASHCAM_QUALITY = "hub_dashcam_quality"
    const val DASHCAM_LOOP_GB = "hub_dashcam_loop_gb"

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
        // FEATURES-v3 (WS0b)
        val themeMode: ThemeMode = ThemeMode.AUTO,
        val ramadanTheme: Boolean = true,
        /** Light screen from sunrise to Maghrib (and in Day mode); off = the dark look all day. */
        val dayLight: Boolean = true,
        /** Extra darkening of the whole car screen at night, 0..50 %. */
        val nightDimPercent: Int = 15,
        val adhkarOn: Boolean = true,
        val welcomeSmart: Boolean = true,
        val parkMeterWarnMin: Int = 10,
        val walletOn: Boolean = true,
        val docRemindDays: Int = 14,
        val camerasOn: Boolean = true,
        val speedLimitFromRoad: Boolean = true,
        val cameraWarnM: Int = 500,
        val bumpsOn: Boolean = true,
        val fatigueOn: Boolean = true,
        /** Weekly OSM refresh of the user's region, on any network while the battery is not low. */
        val roadAutoRefresh: Boolean = true,
        val voiceOn: Boolean = true,
        val autoReplyOn: Boolean = false,
        /** Empty = the built-in Egyptian text. */
        val autoReplyText: String = "",
        /** Comma-separated contact names; empty = everyone except groups. */
        val autoReplyAllow: String = "",
        val guestOn: Boolean = false,
        val travelAutoKm: Int = 80,
        val dashcamOn: Boolean = false,
        /** "720p" or "1080p". */
        val dashcamQuality: String = "720p",
        val dashcamLoopGb: Int = 8,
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
        // FEATURES-v3: ints are stored as ints (putInt), unlike the v1.3.0 string numbers above.
        themeMode = ThemeMode.entries.firstOrNull { it.key == p.getString(THEME_MODE, null) } ?: DEFAULTS.themeMode,
        ramadanTheme = p.getBoolean(RAMADAN_THEME, DEFAULTS.ramadanTheme),
        dayLight = p.getBoolean(DAY_LIGHT, DEFAULTS.dayLight),
        nightDimPercent = p.getInt(NIGHT_DIM_PERCENT, DEFAULTS.nightDimPercent).coerceIn(0, 50),
        adhkarOn = p.getBoolean(ADHKAR_ON, DEFAULTS.adhkarOn),
        welcomeSmart = p.getBoolean(WELCOME_SMART, DEFAULTS.welcomeSmart),
        parkMeterWarnMin = p.getInt(PARK_METER_WARN_MIN, DEFAULTS.parkMeterWarnMin).coerceIn(0, 60),
        walletOn = p.getBoolean(WALLET_ON, DEFAULTS.walletOn),
        docRemindDays = p.getInt(DOC_REMIND_DAYS, DEFAULTS.docRemindDays).coerceIn(0, 90),
        camerasOn = p.getBoolean(CAMERAS_ON, DEFAULTS.camerasOn),
        speedLimitFromRoad = p.getBoolean(SPEED_LIMIT_FROM_ROAD, DEFAULTS.speedLimitFromRoad),
        cameraWarnM = p.getInt(CAMERA_WARN_M, DEFAULTS.cameraWarnM).coerceIn(100, 2000),
        bumpsOn = p.getBoolean(BUMPS_ON, DEFAULTS.bumpsOn),
        fatigueOn = p.getBoolean(FATIGUE_ON, DEFAULTS.fatigueOn),
        roadAutoRefresh = p.getBoolean(ROAD_AUTO_REFRESH, DEFAULTS.roadAutoRefresh),
        voiceOn = p.getBoolean(VOICE_ON, DEFAULTS.voiceOn),
        autoReplyOn = p.getBoolean(AUTOREPLY_ON, DEFAULTS.autoReplyOn),
        autoReplyText = p.getString(AUTOREPLY_TEXT, null)?.trim().orEmpty(),
        autoReplyAllow = p.getString(AUTOREPLY_ALLOW, null)?.trim().orEmpty(),
        guestOn = p.getBoolean(GUEST_ON, DEFAULTS.guestOn),
        travelAutoKm = p.getInt(TRAVEL_AUTO_KM, DEFAULTS.travelAutoKm).coerceIn(20, 1000),
        dashcamOn = p.getBoolean(DASHCAM_ON, DEFAULTS.dashcamOn),
        dashcamQuality = p.getString(DASHCAM_QUALITY, null)?.takeIf { it == "720p" || it == "1080p" } ?: DEFAULTS.dashcamQuality,
        dashcamLoopGb = p.getInt(DASHCAM_LOOP_GB, DEFAULTS.dashcamLoopGb).coerceIn(1, 64),
    )
}
