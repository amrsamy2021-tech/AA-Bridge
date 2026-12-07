package dev.caraalink.hub.road

import android.content.SharedPreferences
import android.util.Log
import dev.caraalink.hub.core.DriveSource
import dev.caraalink.hub.core.DriveState
import dev.caraalink.hub.core.FatigueAlert
import dev.caraalink.hub.core.Hazard
import dev.caraalink.hub.core.HazardKind
import dev.caraalink.hub.core.HazardRepo
import dev.caraalink.hub.core.HazardSource
import dev.caraalink.hub.core.HubSettings
import dev.caraalink.hub.core.MotionEvent
import dev.caraalink.hub.core.MotionEvents
import dev.caraalink.hub.core.RoadSource
import dev.caraalink.hub.core.RoadState
import dev.caraalink.hub.fatigue.FatigueMonitor
import dev.caraalink.hub.fatigue.RestStops
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filterIsInstance
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/**
 * The live road features (FEATURES-v3 F8–F10): GPS fixes through [RoadEngine] against the offline data, bump
 * learning from [MotionEvents], and the rest alert. Runs only while a car screen watches [road], like
 * LiveDriveSource, so nothing reads the GPS or the sensors when the phone is in a pocket.
 */
class LiveRoadSource(
    private val drive: DriveSource,
    private val motion: MotionEvents,
    private val repo: RoadRepository,
    private val hazards: HazardRepo,
    private val prefs: SharedPreferences,
    private val voice: RoadVoice?,
    private val now: () -> Long = System::currentTimeMillis,
) : RoadSource {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val engine = RoadEngine(defaults = { RoadPrefs.defaultLimit(prefs, it) })
    private val fatigue = FatigueMonitor()
    private val limits = LimitSmoother()

    private val _road = MutableStateFlow(RoadState())
    override val road: StateFlow<RoadState> = _road.asStateFlow()

    @Volatile private var last = DriveState()
    private var tripId = 0L
    private var parkedSinceMs: Long? = null
    private var undoJob: Job? = null
    private val pinLock = Mutex()
    @Volatile private var lastPinned: Hazard? = null

    init {
        scope.launch {
            repo.load()
            _road.subscriptionCount.map { it > 0 }.distinctUntilChanged().collectLatest { watched ->
                if (watched) run() else { engine.reset(); limits.reset(); _road.value = RoadState() }
            }
        }
    }

    private suspend fun run() = coroutineScope {
        launch { drive.state.collect(::onDrive) }
        launch {
            while (true) {
                tickFatigue()
                delay(1_000)
            }
        }
        launch {
            motion.events.filterIsInstance<MotionEvent.Bump>().collect(::onBump)
        }
    }

    private suspend fun onDrive(s: DriveState) {
        last = s
        trackTrip(s)
        val lat = s.lat ?: return
        val lon = s.lon ?: return
        if (!s.hasFix) return
        val set = HubSettings.read(prefs)
        val r = engine.onFix(lat, lon, s.bearing.takeIf { s.moving }, now(), repo.index.value,
            RoadEngine.Settings(set.camerasOn, set.cameraWarnM, set.bumpsOn))
        val limitKmh = limits.update(r.limit?.kmh, now())
        _road.update { it.copy(limitKmh = limitKmh, limitSource = r.limit?.source ?: it.limitSource, nextCamera = r.camera, nextBump = r.bump) }
        r.sayCamera?.let { voice?.say(RoadPhrases.camera(it.stage, it.ahead.distanceM, it.ahead.hazard.limitKmh)) }
        r.sayBump?.let { voice?.say(RoadPhrases.bump(it.ahead.distanceM)) }
        // Car test 4: a missing tile downloads only while the car stands (lights, traffic, parked): parsing a big
        // Cairo tile mid-drive competed with the car screen for the phone's CPU.
        if ((set.camerasOn || set.fatigueOn) && !s.moving) scope.launch { runCatching { repo.ensureTile(lat, lon) } }
    }

    /** A new drive starts when the car moves after 10 min parked: bumps count once per drive. */
    private fun trackTrip(s: DriveState) {
        val t = now()
        if (s.moving) {
            val since = parkedSinceMs
            if (tripId == 0L || (since != null && t - since >= NEW_TRIP_AFTER_MS)) tripId = t
            parkedSinceMs = null
        } else if (parkedSinceMs == null) {
            parkedSinceMs = t
        }
    }

    private fun tickFatigue() {
        if (!HubSettings.read(prefs).fatigueOn) {
            if (_road.value.fatigue != null) _road.update { it.copy(fatigue = null) }
            return
        }
        val alert = fatigue.tick(now(), last.moving)
        val shown = _road.value.fatigue
        when {
            alert == null && shown != null -> _road.update { it.copy(fatigue = null) }
            alert != null && (shown == null || shown.reason != alert.reason || shown.drivingMinutes != alert.drivingMinutes) -> {
                // The rest stop is picked once per alert, so the card does not jump between places while driving.
                val stop = shown?.restStop ?: last.lat?.let { lat ->
                    last.lon?.let { lon -> RestStops.pick(repo.index.value, lat, lon, last.bearing) }
                }
                val next = FatigueAlert(alert.reason, alert.drivingMinutes, stop)
                _road.update { it.copy(fatigue = next) }
                if (shown == null) voice?.say(RoadPhrases.fatigue(next))
            }
        }
    }

    private suspend fun onBump(e: MotionEvent.Bump) {
        if (!HubSettings.read(prefs).bumpsOn) return
        val lat = e.lat ?: return
        val lon = e.lon ?: return
        val nearby = repo.index.value.bumpsNear(lat, lon, BumpLearner.CLUSTER_M * 2)
        BumpLearner.onHit(lat, lon, tripId, now(), nearby)?.let { h ->
            runCatching { hazards.upsert(h) }.onFailure { Log.w(TAG, "bump save: ${it.message}") }
            Log.i(TAG, "bump hit %.2f g → ${h.confirmations} drive(s)".format(e.g))
        }
    }

    override suspend fun addCameraHere(): Long? = pinLock.withLock { pinCamera() }

    private suspend fun pinCamera(): Long? {
        val s = last
        val lat = s.lat
        val lon = s.lon
        // No fix: null, and the caller says so (the pin turns red, the voice assistant answers).
        if (!s.hasFix || lat == null || lon == null) return null
        val bearing = s.bearing.takeIf { s.moving }
        // The index catches up with the database a moment later, so the last pin counts too (fast double taps).
        val nearby = repo.index.value.camerasNear(lat, lon, CameraPins.SAME_SPOT_M) + listOfNotNull(lastPinned)
        // Already known (a double tap): nothing new to save or undo.
        CameraPins.existing(lat, lon, bearing, nearby)?.let { return it.id }
        val h = Hazard(
            id = 0, kind = HazardKind.CAMERA, source = HazardSource.USER, lat = lat, lon = lon,
            // The car's heading: the camera then warns only on this side of the road. Parked = both ways.
            bearingDeg = bearing, limitKmh = _road.value.limitKmh, confirmations = 0,
            createdMs = now(), note = null,
        )
        val id = hazards.upsert(h)
        lastPinned = h.copy(id = id)
        _road.update { it.copy(justAddedCameraId = id) }
        voice?.say(RoadPhrases.CAMERA_SAVED, alert = false)
        undoJob?.cancel()
        undoJob = scope.launch {
            delay(UNDO_MS)
            _road.update { if (it.justAddedCameraId == id) it.copy(justAddedCameraId = null) else it }
        }
        return id
    }

    override suspend fun undoAddCamera(id: Long) {
        if (lastPinned?.id == id) lastPinned = null
        hazards.delete(id)
        _road.update { if (it.justAddedCameraId == id) it.copy(justAddedCameraId = null) else it }
    }

    override suspend fun notABump(id: Long) {
        // A mapped OSM bump (negative id) is not stored here: «مش مطب» just hides this card.
        hazards.all.first().firstOrNull { it.id == id && it.kind == HazardKind.BUMP }?.let { hazards.upsert(BumpLearner.dismiss(it)) }
        _road.update { if (it.nextBump?.hazard?.id == id) it.copy(nextBump = null) else it }
    }

    override fun snoozeFatigue() {
        fatigue.snooze(now())
        _road.update { it.copy(fatigue = null) }
    }

    override fun dismissFatigue() {
        fatigue.dismiss(now())
        _road.update { it.copy(fatigue = null) }
    }

    companion object {
        private const val TAG = "HubRoad"
        const val UNDO_MS = 5_000L
        private const val NEW_TRIP_AFTER_MS = 10 * 60_000L
    }
}
