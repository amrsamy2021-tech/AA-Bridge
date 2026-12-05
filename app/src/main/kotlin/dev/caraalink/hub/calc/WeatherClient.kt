package dev.caraalink.hub.calc

import dev.caraalink.hub.core.Weather
import org.json.JSONObject
import kotlin.math.roundToInt

/** Open-Meteo (free, no key). Pure: builds the URL and parses the answer; the module does the I/O. */
object WeatherClient {

    /** Refresh period; the screens show the cached value in between. */
    const val REFRESH_MS = 30 * 60_000L

    fun url(lat: Double, lon: Double): String =
        "https://api.open-meteo.com/v1/forecast?latitude=%.4f&longitude=%.4f".format(java.util.Locale.US, lat, lon) +
            "&current=temperature_2m,weather_code&daily=temperature_2m_max,temperature_2m_min" +
            "&timezone=auto&forecast_days=1"

    /** Null when the body is not an Open-Meteo forecast. */
    fun parse(body: String, city: String?, nowMs: Long): Weather? = runCatching {
        val o = JSONObject(body)
        val cur = o.getJSONObject("current")
        val daily = o.getJSONObject("daily")
        Weather(
            tempC = cur.getDouble("temperature_2m").roundToInt(),
            code = cur.getInt("weather_code"),
            maxC = daily.getJSONArray("temperature_2m_max").getDouble(0).roundToInt(),
            minC = daily.getJSONArray("temperature_2m_min").getDouble(0).roundToInt(),
            city = city,
            fetchedAtMs = nowMs,
        )
    }.getOrNull()

    /** Minutes since [w] was fetched, for the "updated N min ago" line when offline. */
    fun ageMinutes(w: Weather, nowMs: Long): Long = ((nowMs - w.fetchedAtMs).coerceAtLeast(0)) / 60_000L

    fun isStale(w: Weather?, nowMs: Long): Boolean = w == null || nowMs - w.fetchedAtMs >= REFRESH_MS
}
