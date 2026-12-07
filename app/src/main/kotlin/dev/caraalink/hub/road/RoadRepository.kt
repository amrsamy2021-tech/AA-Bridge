package dev.caraalink.hub.road

import android.util.Log
import dev.caraalink.hub.core.Hazard
import dev.caraalink.hub.core.HazardKind
import dev.caraalink.hub.core.HazardRepo
import dev.caraalink.hub.core.HazardSource
import dev.caraalink.hub.core.TripRepo
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/**
 * Owns the offline road data: OSM tiles on disk ([TileStore]) plus cameras and bumps in the Hub database
 * ([HazardRepo]). OSM cameras are mirrored into the hazard store on every refresh with `replaceOsm`, which never
 * touches the user's own cameras or learned bumps.
 */
class RoadRepository(
    private val store: TileStore,
    private val client: OverpassClient,
    private val hazards: HazardRepo,
    private val trips: TripRepo,
    scope: CoroutineScope,
    private val now: () -> Long = System::currentTimeMillis,
) {
    data class Status(
        val refreshing: Boolean = false,
        val lastRefreshMs: Long? = null,
        val tiles: Int = 0,
        val osmCameras: Int = 0,
        val userCameras: Int = 0,
        val bumps: Int = 0,
        /** Tiles the last refresh could not download (offline, servers busy). */
        val failedTiles: Int = 0,
    )

    private val tiles = MutableStateFlow<Map<TileKey, TileData>>(emptyMap())
    private val refreshing = MutableStateFlow(false)
    private val failed = MutableStateFlow(0)
    private val refreshLock = Mutex()
    private val tileTries = HashMap<TileKey, Long>()

    /** Rebuilt whenever a tile, camera or bump changes. */
    val index: StateFlow<RoadIndex> = combine(tiles, hazards.all) { t, h ->
        RoadIndex(t.values, h.filter { it.kind == HazardKind.BUMP || it.kind == HazardKind.CAMERA })
    }.stateIn(scope, SharingStarted.Eagerly, RoadIndex.EMPTY)

    val status: StateFlow<Status> = combine(tiles, hazards.all, refreshing, failed) { t, h, busy, bad ->
        Status(
            refreshing = busy,
            lastRefreshMs = store.lastFetchMs(),
            tiles = t.size,
            osmCameras = h.count { it.kind == HazardKind.CAMERA && it.source == HazardSource.OSM },
            userCameras = h.count { it.kind == HazardKind.CAMERA && it.source == HazardSource.USER },
            bumps = h.count(BumpLearner::isConfirmed) + t.values.sumOf { it.bumps.size },
            failedTiles = bad,
        )
    }.stateIn(scope, SharingStarted.Eagerly, Status())

    val isRefreshing: StateFlow<Boolean> = refreshing.asStateFlow()

    /** Loads the cache from disk; call once at start. */
    suspend fun load() = withContext(Dispatchers.IO) { tiles.value = store.readAll() }

    /**
     * Downloads the user's region (tiles of past drives plus around [here]). [force] = every tile, else only
     * tiles older than a week. Returns how many tiles failed.
     */
    suspend fun refreshRegion(here: Pair<Double, Double>?, force: Boolean): Int = refreshLock.withLock {
        refreshing.value = true
        try {
            val polylines = runCatching { trips.trips.first().map { it.polyline } }.getOrDefault(emptyList())
            val wanted = RoadRegion.tilesFor(polylines, here)
            val todo = wanted.filter { force || isOld(it) || RoadRegion.isStale(store.fetchedAt(it), now()) }
            var bad = 0
            for (key in todo) if (!download(key)) bad++
            failed.value = bad
            mirrorOsmCameras()
            Log.i(TAG, "refresh: ${todo.size - bad}/${todo.size} tiles (region ${wanted.size})")
            bad
        } finally {
            refreshing.value = false
        }
    }

    /**
     * The car is on a tile we have never downloaded: fetch it now (when online). Tried at most once per
     * [retryMs] per tile, so a dead zone never turns into a request loop.
     */
    suspend fun ensureTile(lat: Double, lon: Double, retryMs: Long = 10 * 60_000L) {
        val key = TileKey.of(lat, lon)
        if (key in tiles.value && !isOld(key)) return
        val last = synchronized(tileTries) { tileTries[key] }
        if (last != null && now() - last < retryMs) return
        synchronized(tileTries) { tileTries[key] = now() }
        if (refreshLock.isLocked) return // a full refresh is running and will cover it
        refreshLock.withLock { if (download(key)) mirrorOsmCameras() }
    }

    /** User cameras from a GPX file. Waypoints closer than 20 m to an existing camera are skipped. Returns the count added. */
    suspend fun importGpx(points: List<Gpx.Point>): Int {
        val existing = hazards.all.first().filter { it.kind == HazardKind.CAMERA }.toMutableList()
        var added = 0
        for (p in points) {
            if (existing.any { RoadGeo.distanceM(it.lat, it.lon, p.lat, p.lon) < DUPLICATE_M }) continue
            val h = Hazard(0, HazardKind.CAMERA, HazardSource.USER, p.lat, p.lon, null, p.limitKmh, 0, now(), p.name)
            hazards.upsert(h)
            existing += h
            added++
        }
        return added
    }

    /** Saved by an older app, without what the current format adds (OSM bumps): fetched again once. */
    private fun isOld(key: TileKey): Boolean = (tiles.value[key]?.format ?: TileCodec.FORMAT) < TileCodec.FORMAT

    private suspend fun download(key: TileKey): Boolean {
        val data = client.fetch(key) ?: return false
        withContext(Dispatchers.IO) { store.write(key, data, now()) }
        tiles.update { it + (key to data) }
        return true
    }

    private suspend fun mirrorOsmCameras() {
        val cams = tiles.value.values.flatMap { it.cameras }.distinctBy { it.osmId }.map { it.toHazard(now()) }
        hazards.replaceOsm(cams)
    }

    private companion object {
        const val TAG = "HubRoad"
        const val DUPLICATE_M = 20.0
    }
}
