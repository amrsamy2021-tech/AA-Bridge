package dev.caraalink.hub.modules

import android.content.Context
import androidx.preference.PreferenceManager
import dev.caraalink.hub.core.HubServices
import dev.caraalink.hub.core.HubSettings
import dev.caraalink.hub.core.RoadSource
import dev.caraalink.hub.road.LiveRoadSource
import dev.caraalink.hub.road.OverpassClient
import dev.caraalink.hub.road.RoadPrefs
import dev.caraalink.hub.road.RoadRefreshWorker
import dev.caraalink.hub.road.RoadRepository
import dev.caraalink.hub.road.RoadVoice
import dev.caraalink.hub.road.TileStore
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import java.io.File

/**
 * Live road safety (WS7, FEATURES-v3 F8–F10): offline OSM data, cameras, learned bumps, rest alert.
 * One instance per process; the phone settings and the refresh worker share its [repository].
 */
object RoadModule {
    @Volatile private var source: LiveRoadSource? = null
    @Volatile private var repo: RoadRepository? = null

    fun create(context: Context): RoadSource = source ?: synchronized(this) {
        source ?: run {
            val app = context.applicationContext
            val prefs = PreferenceManager.getDefaultSharedPreferences(app)
            RoadRefreshWorker.schedule(app, HubSettings.read(prefs).roadAutoRefresh)
            LiveRoadSource(
                drive = DriveModule.create(app),
                motion = MotionModule.create(app),
                repo = repository(app),
                hazards = StoreModule.create(app).hazards,
                prefs = prefs,
                voice = RoadVoice(app, voiceOn = { RoadPrefs.voice(prefs) }),
            )
        }.also { source = it }
    }

    /** The offline data store, also used by the phone settings and [RoadRefreshWorker]. */
    fun repository(context: Context): RoadRepository = repo ?: synchronized(this) {
        repo ?: run {
            val app = context.applicationContext
            val stores = StoreModule.create(app)
            RoadRepository(
                store = TileStore(File(app.filesDir, "road/tiles")),
                client = OverpassClient(),
                hazards = stores.hazards,
                trips = stores.trips,
                scope = CoroutineScope(SupervisorJob() + Dispatchers.Default),
            )
        }.also { repo = it }
    }

    /** Where the car was last seen, so a refresh always covers the current area too. */
    fun lastPosition(): Pair<Double, Double>? = runCatching {
        HubServices.drive.state.value.let { s -> s.lat?.let { lat -> s.lon?.let { lon -> lat to lon } } }
    }.getOrNull()
}
