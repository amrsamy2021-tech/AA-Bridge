package dev.caraalink.hub.road

import android.util.Log
import dev.caraalink.BuildConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder

/**
 * Downloads one tile from Overpass. Polite by design (FEATURES-v3 §4 networking): one request at a time, at
 * least [minGapMs] apart, a User-Agent that names the app and nothing about the user, and the next public
 * instance only when one is busy (HTTP 429/504).
 */
class OverpassClient(
    private val endpoints: List<String> = Overpass.ENDPOINTS,
    private val minGapMs: Long = 10_000,
    private val now: () -> Long = System::currentTimeMillis,
) {
    private val lock = Mutex()
    private var lastCallMs = 0L

    /** The parsed tile, or null when every instance failed or answered something that is not Overpass JSON. */
    suspend fun fetch(tile: TileKey): TileData? = lock.withLock {
        val wait = lastCallMs + minGapMs - now()
        if (wait > 0) delay(wait)
        val query = Overpass.query(tile)
        for (url in endpoints) {
            lastCallMs = now()
            val body = runCatching { post(url, query) }
                .onFailure { Log.i(TAG, "overpass ${tile.id} @ $url: ${it.message}") }
                .getOrNull() ?: continue
            Overpass.parse(body)?.let { return@withLock it }
            Log.i(TAG, "overpass ${tile.id} @ $url: not JSON")
        }
        null
    }

    private suspend fun post(url: String, query: String): String = withContext(Dispatchers.IO) {
        val c = URL(url).openConnection() as HttpURLConnection
        try {
            c.requestMethod = "POST"
            c.connectTimeout = 15_000
            c.readTimeout = 100_000
            c.doOutput = true
            c.setRequestProperty("User-Agent", USER_AGENT)
            c.setRequestProperty("Content-Type", "application/x-www-form-urlencoded; charset=utf-8")
            c.outputStream.use { it.write(("data=" + URLEncoder.encode(query, "UTF-8")).toByteArray()) }
            val code = c.responseCode
            if (code != HttpURLConnection.HTTP_OK) throw IOException("HTTP $code")
            c.inputStream.bufferedReader().use { it.readText() }
        } finally {
            c.disconnect()
        }
    }

    private companion object {
        const val TAG = "HubRoad"
        val USER_AGENT = "AA-Bridge-plus/${BuildConfig.VERSION_NAME} (offline speed-camera cache; personal use)"
    }
}
