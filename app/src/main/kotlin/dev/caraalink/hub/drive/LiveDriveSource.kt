package dev.caraalink.hub.drive

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.SharedPreferences
import android.content.pm.PackageManager
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.media.AudioManager
import android.media.ToneGenerator
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.util.Log
import androidx.preference.PreferenceManager
import dev.caraalink.hub.core.DriveSource
import dev.caraalink.hub.core.DriveState
import dev.caraalink.hub.core.FuelRepo
import dev.caraalink.hub.core.HubSettings
import dev.caraalink.hub.core.ParkingRepo
import dev.caraalink.hub.core.Trip
import dev.caraalink.hub.core.TripRepo
import dev.caraalink.hub.alerts.AlertMute
import dev.caraalink.hub.insights.LiveDriveInsights
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

/**
 * The phone's GPS feeding [DriveEngine] at 1 Hz.
 *
 * - [start]/[stop] come from CarSession on link up/down: they open and close a trip and save the parking spot.
 * - Location also runs while anything watches [state] (the Hub on the car, or Hub preview in live mode),
 *   so the speed is live even without a car; trips are recorded only between [start] and [stop].
 * - Location permission comes from the app's existing setup flow and the link's foreground service
 *   (type `location`); without it the state simply stays without a fix.
 */
class LiveDriveSource(
    context: Context,
    private val trips: TripRepo,
    private val parking: ParkingRepo,
    fuel: FuelRepo,
    /** Report and performance recording (FEATURES-v3 F6/F7); fed every accepted fix while a session is on. */
    private val insights: LiveDriveInsights? = null,
    private val prefs: SharedPreferences = PreferenceManager.getDefaultSharedPreferences(context),
    private val now: () -> Long = System::currentTimeMillis,
    /** «طوارئ» and the over-speed snooze last one drive: cleared when the car link ends. */
    private val mute: AlertMute = AlertMute.shared,
) : DriveSource {

    private val app = context.applicationContext
    private val main = Handler(Looper.getMainLooper())
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val ownPrefs = app.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    @Volatile private var litersPer100: Float? = null
    private val engine = DriveEngine(
        limitKmh = { HubSettings.read(prefs).speedLimitKmh },
        litersPer100 = { litersPer100 },
        priceEgpPerL = { HubSettings.read(prefs).fuelPriceEgpPerL },
    )

    private val _state = MutableStateFlow(DriveState())
    override val state: StateFlow<DriveState> = _state.asStateFlow()

    private val _bestZeroTo100 = MutableStateFlow(ownPrefs.getFloat(KEY_BEST_0_100, 0f).takeIf { it > 0f })
    /** Best 0–100 km/h in seconds, kept across restarts. Not in the contracts yet; the Speedo screen can read it here. */
    val bestZeroTo100Sec: StateFlow<Float?> = _bestZeroTo100.asStateFlow()

    private var sessionOn = false
    private var listening = false
    private var watchers = 0
    private var tone: ToneGenerator? = null

    private val listener = LocationListener { loc -> onLocation(loc) }
    private val ticker = object : Runnable {
        override fun run() {
            handle(engine.tick(now()))
            main.postDelayed(this, 1_000)
        }
    }

    init {
        engine.zeroTo100.bestSec = _bestZeroTo100.value
        scope.launch { fuel.litersPer100.collect { litersPer100 = it } }
        scope.launch {
            _state.subscriptionCount.map { it > 0 }.distinctUntilChanged().collect { watched ->
                main.post {
                    watchers = if (watched) 1 else 0
                    updateListening()
                }
            }
        }
    }

    override fun start() {
        main.post {
            if (sessionOn) return@post
            sessionOn = true
            engine.startSession(now())
            _state.value = engine.state
            updateListening()
        }
    }

    override fun stop() {
        main.post {
            if (!sessionOn) return@post
            sessionOn = false
            val end = engine.endSession(now())
            _state.value = engine.state
            insights?.end()
            mute.reset()
            end.trip?.let(::saveTrip)
            end.parking?.let { spot -> scope.launch { runCatching { parking.save(spot) }.onFailure { log(it) } } }
            updateListening()
        }
    }

    private fun onLocation(loc: Location) {
        countFix()
        val fix = GpsFix(
            timeMs = now(), lat = loc.latitude, lon = loc.longitude,
            speedMps = if (loc.hasSpeed()) loc.speed else null,
            accuracyM = if (loc.hasAccuracy()) loc.accuracy else null,
            bearingDeg = if (loc.hasBearing()) loc.bearing else null,
        )
        val e = engine.onFix(fix)
        handle(e)
        if (sessionOn && e.accepted) insights?.onFix(fix, engine.state)
    }

    private fun handle(e: DriveEngine.Events) {
        _state.value = engine.state
        // The over-speed tone now comes from the on-screen warning (ui/speedo/OverSpeed.kt), which repeats it until
        // the driver taps "تمام"; a second one-shot beep here would double it.
        e.zeroTo100Sec?.let {
            val best = engine.zeroTo100.bestSec
            if (best != null && best != _bestZeroTo100.value) {
                _bestZeroTo100.value = best
                ownPrefs.edit().putFloat(KEY_BEST_0_100, best).apply()
            }
        }
        e.finishedTrip?.let(::saveTrip)
    }

    private fun saveTrip(t: Trip) {
        scope.launch { runCatching { trips.save(t) }.onFailure { log(it) } }
    }

    private fun updateListening() {
        val want = sessionOn || watchers > 0
        if (want && !listening) listening = startLocation()
        if (!want && listening) {
            runCatching { app.getSystemService(LocationManager::class.java).removeUpdates(listener) }
            main.removeCallbacks(ticker)
            tone?.release()
            tone = null
            listening = false
        }
    }

    @SuppressLint("MissingPermission") // checked just above the request
    private fun startLocation(): Boolean {
        val fine = app.checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED
        if (!fine) {
            Log.i(TAG, "no fine location permission; speed stays off")
            return false
        }
        val lm = app.getSystemService(LocationManager::class.java) ?: return false
        val provider = pickProvider(lm) ?: run {
            Log.i(TAG, "no location provider enabled")
            return false
        }
        return try {
            // minTime 0: every fix the GNSS chip produces (usually 1 Hz, often more), no extra batching (PLAN §8 row 24).
            lm.requestLocationUpdates(provider, 0L, 0f, listener, Looper.getMainLooper())
            main.removeCallbacks(ticker)
            main.postDelayed(ticker, 1_000)
            Log.i(TAG, "location on ($provider)")
            warmStart(lm, provider)
            true
        } catch (e: SecurityException) {
            log(e)
            false
        } catch (e: IllegalArgumentException) {
            log(e)
            false
        }
    }

    /**
     * Raw GPS first: its Doppler speed arrives without the fused provider's smoothing, which made the gauge lag
     * (PLAN §8 row 24). Fused (Android 12+) only when GPS is off.
     */
    private fun pickProvider(lm: LocationManager): String? {
        val enabled = lm.getProviders(true)
        if (LocationManager.GPS_PROVIDER in enabled) return LocationManager.GPS_PROVIDER
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && LocationManager.FUSED_PROVIDER in enabled) {
            return LocationManager.FUSED_PROVIDER
        }
        return null
    }

    /** Shows speed from a fresh last-known fix (< 5 s old) right away instead of waiting for the first update. */
    @SuppressLint("MissingPermission") // only called after the permission check in startLocation()
    private fun warmStart(lm: LocationManager, provider: String) {
        runCatching {
            val last = lm.getLastKnownLocation(provider) ?: return
            val ageMs = (android.os.SystemClock.elapsedRealtimeNanos() - last.elapsedRealtimeNanos) / 1_000_000
            if (ageMs in 0..WARM_MAX_AGE_MS) onLocation(last)
        }.onFailure { log(it) }
    }

    private var rateCount = 0
    private var rateSinceMs = 0L

    /** Logs the fix rate every 10 s while listening (tune minTime / provider from a field log). */
    private fun countFix() {
        val t = now()
        if (rateSinceMs == 0L) rateSinceMs = t
        rateCount++
        if (t - rateSinceMs >= 10_000) {
            Log.i(TAG, "fix rate %.1f/s".format(rateCount * 1000f / (t - rateSinceMs)))
            rateCount = 0
            rateSinceMs = t
        }
    }

    private fun beep() {
        runCatching {
            val t = tone ?: ToneGenerator(AudioManager.STREAM_NOTIFICATION, 90).also { tone = it }
            t.startTone(ToneGenerator.TONE_PROP_BEEP2, 400)
        }.onFailure { log(it) }
    }

    private fun log(t: Throwable) = Log.w(TAG, "drive: ${t.message}", t)

    companion object {
        private const val TAG = "HubDrive"
        private const val WARM_MAX_AGE_MS = 5_000L
        private const val PREFS = "hub_drive"
        private const val KEY_BEST_0_100 = "best_0_100_s"
    }
}
