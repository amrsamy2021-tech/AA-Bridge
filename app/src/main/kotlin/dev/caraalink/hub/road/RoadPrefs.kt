package dev.caraalink.hub.road

import android.content.SharedPreferences
import dev.caraalink.hub.core.HubSettings

/**
 * WS7's own preference keys, next to the shared ones in [HubSettings] (hub_cameras_on, hub_camera_warn_m,
 * hub_bumps_on, hub_fatigue_on, hub_road_auto_refresh). Numbers are ints (putInt), like the other v3 keys.
 */
object RoadPrefs {
    /** Speak camera, bump and rest alerts (a chime always plays). Boolean, default true. */
    const val VOICE = "hub_road_voice"
    /** Default limit for a road type without `maxspeed`: [LIMIT_PREFIX] + class name in lower case. Int km/h. */
    const val LIMIT_PREFIX = "hub_road_limit_"

    val WARN_CHOICES_M = listOf(300, 500, 800)
    val LIMIT_RANGE = 20..140

    fun voice(p: SharedPreferences): Boolean = p.getBoolean(VOICE, true)
    fun setVoice(p: SharedPreferences, on: Boolean) = p.edit().putBoolean(VOICE, on).apply()

    fun defaultLimit(p: SharedPreferences, c: RoadClass): Int =
        p.getInt(LIMIT_PREFIX + c.name.lowercase(), c.defaultKmh).coerceIn(LIMIT_RANGE)

    fun setDefaultLimit(p: SharedPreferences, c: RoadClass, kmh: Int) =
        p.edit().putInt(LIMIT_PREFIX + c.name.lowercase(), kmh.coerceIn(LIMIT_RANGE)).apply()

    fun setBoolean(p: SharedPreferences, key: String, on: Boolean) = p.edit().putBoolean(key, on).apply()
    fun setWarnM(p: SharedPreferences, m: Int) = p.edit().putInt(HubSettings.CAMERA_WARN_M, m.coerceIn(100, 2000)).apply()
}
