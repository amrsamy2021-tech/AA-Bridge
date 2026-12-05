package dev.caraalink.hub.modules

import android.content.Context
import android.location.Geocoder
import androidx.preference.PreferenceManager
import dev.caraalink.hub.calc.LatLon
import dev.caraalink.hub.calc.LiveWeatherSource
import dev.caraalink.hub.calc.WeatherCache
import dev.caraalink.hub.core.Weather
import dev.caraalink.hub.core.WeatherSource
import java.net.HttpURLConnection
import java.net.URL
import java.time.Clock
import java.util.Locale
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.withContext

/** Live weather (WS2): Open-Meteo, no key, refreshed every 30 min, last forecast kept for offline. */
object WeatherModule {
    fun create(context: Context): WeatherSource {
        val ctx = context.applicationContext
        val src = LiveWeatherSource(
            clock = Clock.systemDefaultZone(),
            cache = PrefsWeatherCache(ctx),
            location = { PrayerModule.location(ctx) },
            city = { cityName(ctx, it) },
            fetch = ::httpGet,
            scope = CoroutineScope(SupervisorJob() + Dispatchers.IO),
        )
        src.start()
        return src
    }

    private suspend fun httpGet(url: String): String = withContext(Dispatchers.IO) {
        val c = URL(url).openConnection() as HttpURLConnection
        try {
            c.connectTimeout = 8_000
            c.readTimeout = 8_000
            check(c.responseCode == 200) { "HTTP ${c.responseCode}" }
            c.inputStream.bufferedReader().use { it.readText() }
        } finally {
            c.disconnect()
        }
    }

    @Suppress("DEPRECATION") // the listener form needs API 33; this runs on IO already
    private fun cityName(context: Context, p: LatLon): String? {
        if (!Geocoder.isPresent()) return null
        val a = Geocoder(context, Locale.getDefault()).getFromLocation(p.lat, p.lon, 1)?.firstOrNull() ?: return null
        return a.locality ?: a.subAdminArea ?: a.adminArea
    }
}

/** The last forecast in SharedPreferences, so the Home card has something to show at once. */
private class PrefsWeatherCache(context: Context) : WeatherCache {
    private val p = PreferenceManager.getDefaultSharedPreferences(context)
    override fun load(): Weather? {
        if (!p.contains(K_AT)) return null
        return Weather(
            tempC = p.getInt(K_T, 0), code = p.getInt(K_CODE, 0), maxC = p.getInt(K_MAX, 0), minC = p.getInt(K_MIN, 0),
            city = p.getString(K_CITY, null), fetchedAtMs = p.getLong(K_AT, 0),
        )
    }
    override fun save(w: Weather) {
        p.edit().putInt(K_T, w.tempC).putInt(K_CODE, w.code).putInt(K_MAX, w.maxC).putInt(K_MIN, w.minC)
            .putString(K_CITY, w.city).putLong(K_AT, w.fetchedAtMs).apply()
    }
    private companion object {
        const val K_T = "hub_wx_temp"; const val K_CODE = "hub_wx_code"; const val K_MAX = "hub_wx_max"
        const val K_MIN = "hub_wx_min"; const val K_CITY = "hub_wx_city"; const val K_AT = "hub_wx_at"
    }
}
