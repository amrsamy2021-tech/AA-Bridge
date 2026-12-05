package dev.caraalink.hub.modules

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.location.LocationManager
import androidx.preference.PreferenceManager
import dev.caraalink.hub.calc.LatLon
import dev.caraalink.hub.calc.LivePrayerSource
import dev.caraalink.hub.core.HubServices
import dev.caraalink.hub.core.HubSettings
import dev.caraalink.hub.core.PrayerSource
import dev.caraalink.hub.ui.prayer.AdhanPlayer
import java.time.Clock
import java.util.Locale
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob

/**
 * Live prayer times (WS2): Adhan library, Egyptian method, no network. Place = the car's GPS fix, else the
 * phone's last known location, else the last place used, else Cairo. Plays the adhan when enabled.
 */
object PrayerModule {
    private const val LAST_LAT = "hub_last_lat"
    private const val LAST_LON = "hub_last_lon"

    fun create(context: Context): PrayerSource {
        val ctx = context.applicationContext
        val prefs = PreferenceManager.getDefaultSharedPreferences(ctx)
        val src = LivePrayerSource(
            clock = Clock.systemDefaultZone(),
            location = { location(ctx) },
            hijriOffset = { HubSettings.read(prefs).hijriOffsetDays },
            locale = { Locale.getDefault() },
            onPrayerTime = { p -> if (HubSettings.read(prefs).adhanEnabled) AdhanPlayer.play(ctx, p.name) },
        )
        src.start(CoroutineScope(SupervisorJob() + Dispatchers.Default))
        return src
    }

    /** Where to compute for; remembers the last real fix so a cold start without GPS stays right. */
    fun location(context: Context): LatLon {
        val prefs = PreferenceManager.getDefaultSharedPreferences(context)
        val fix = runCatching { HubServices.drive.state.value }.getOrNull()
            ?.takeIf { it.hasFix && it.lat != null && it.lon != null }
            ?.let { LatLon(it.lat!!, it.lon!!) }
            ?: lastKnown(context)
        if (fix != null) {
            prefs.edit().putString(LAST_LAT, fix.lat.toString()).putString(LAST_LON, fix.lon.toString()).apply()
            return fix
        }
        val lat = prefs.getString(LAST_LAT, null)?.toDoubleOrNull()
        val lon = prefs.getString(LAST_LON, null)?.toDoubleOrNull()
        return if (lat != null && lon != null) LatLon(lat, lon) else LatLon.CAIRO
    }

    private fun lastKnown(context: Context): LatLon? {
        val granted = listOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION)
            .any { context.checkSelfPermission(it) == PackageManager.PERMISSION_GRANTED }
        if (!granted) return null
        val lm = context.getSystemService(LocationManager::class.java) ?: return null
        return runCatching {
            lm.getProviders(true).mapNotNull { lm.getLastKnownLocation(it) }.maxByOrNull { it.time }
                ?.let { LatLon(it.latitude, it.longitude) }
        }.getOrNull()
    }
}
