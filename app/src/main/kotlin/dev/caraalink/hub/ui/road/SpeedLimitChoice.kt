package dev.caraalink.hub.ui.road

import android.content.SharedPreferences
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.preference.PreferenceManager
import dev.caraalink.hub.core.HubServices
import dev.caraalink.hub.core.HubSettings
import dev.caraalink.hub.core.RoadState
import dev.caraalink.hub.ui.LocalHubSettings

/**
 * The limit the over-speed warning uses right now. [fromRoad] = it is the road's own limit (OSM or the default
 * for the road type), so the warning can offer «التزم بحدّي» with [mineKmh], the driver's own setting.
 */
data class ActiveLimit(val kmh: Int, val fromRoad: Boolean, val mineKmh: Int)

/**
 * Pure part of [rememberSpeedLimit]: the road's limit when known, cameras are on, and the driver has not chosen
 * to keep to his own limit (car test 4); else his setting.
 */
fun effectiveLimit(road: RoadState, camerasOn: Boolean, settingKmh: Int, followRoad: Boolean = true): ActiveLimit {
    val roadKmh = road.limitKmh?.takeIf { camerasOn && followRoad }
    return ActiveLimit(roadKmh ?: settingKmh, fromRoad = roadKmh != null, mineKmh = settingKmh)
}

fun effectiveLimitKmh(road: RoadState, camerasOn: Boolean, settingKmh: Int, followRoad: Boolean = true): Int =
    effectiveLimit(road, camerasOn, settingKmh, followRoad).kmh

/**
 * [effectiveLimit] for the car screen. The "follow the road" switch is read live from the preferences, because
 * the over-speed card itself flips it and the screen's settings are a snapshot taken when it showed.
 */
@Composable
fun rememberSpeedLimit(): ActiveLimit {
    val s = LocalHubSettings.current
    val road by HubServices.road.road.collectAsState()
    val followRoad = rememberFollowRoadLimit(s.speedLimitFromRoad)
    return effectiveLimit(road, s.camerasOn, s.speedLimitKmh, followRoad)
}

@Composable
fun rememberSpeedLimitKmh(): Int = rememberSpeedLimit().kmh

/** «التزم بحدّي»: from now on the warning keeps to the driver's own limit; the phone settings switch it back. */
fun keepToMyLimit(prefs: SharedPreferences) = prefs.edit().putBoolean(HubSettings.SPEED_LIMIT_FROM_ROAD, false).apply()

@Composable
private fun rememberFollowRoadLimit(initial: Boolean): Boolean {
    val prefs = PreferenceManager.getDefaultSharedPreferences(LocalContext.current)
    var follow by remember { mutableStateOf(prefs.getBoolean(HubSettings.SPEED_LIMIT_FROM_ROAD, initial)) }
    DisposableEffect(prefs) {
        val listener = SharedPreferences.OnSharedPreferenceChangeListener { p, key ->
            if (key == HubSettings.SPEED_LIMIT_FROM_ROAD) follow = p.getBoolean(key, true)
        }
        prefs.registerOnSharedPreferenceChangeListener(listener)
        onDispose { prefs.unregisterOnSharedPreferenceChangeListener(listener) }
    }
    return follow
}
