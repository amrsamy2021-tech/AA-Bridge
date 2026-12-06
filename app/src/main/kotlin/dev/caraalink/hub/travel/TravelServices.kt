package dev.caraalink.hub.travel

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.location.Geocoder
import android.net.Uri
import android.util.Log
import androidx.preference.PreferenceManager
import dev.caraalink.hub.calc.Ws2Prefs
import dev.caraalink.hub.core.FuelFill
import dev.caraalink.hub.core.HazardKind
import dev.caraalink.hub.core.HubServices
import dev.caraalink.hub.core.Trip
import dev.caraalink.hub.media.MapsNavParser
import dev.caraalink.hub.ui.fuel.Refuel
import dev.caraalink.hub.ui.welcome.DuaPlayer
import java.net.HttpURLConnection
import java.net.URL
import java.time.Clock
import java.util.Locale
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Where the car screens get travel mode. The live engine is built on first use from [HubServices]
 * (drive, Maps navigation, fuel log, trips, road-safety cameras); tests and previews set [override].
 */
object TravelServices {
    private const val TAG = "Travel"

    /** A fixed source for screenshots and the Hub preview; null = live. */
    @Volatile var override: TravelSource? = null

    @Volatile private var live: TravelSource? = null

    fun source(context: Context): TravelSource = override ?: live ?: synchronized(this) {
        live ?: create(context.applicationContext).also { live = it }
    }

    /** Opens Google Maps navigation to [place] on the phone (Android Auto then shows it). False when Maps is missing. */
    fun openInMaps(context: Context, place: Place): Boolean {
        val uri = Uri.parse("google.navigation:q=%.6f,%.6f&mode=d".format(Locale.US, place.point.lat, place.point.lon))
        val intent = Intent(Intent.ACTION_VIEW, uri).setPackage(MapsNavParser.MAPS_PACKAGE).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        return try {
            context.startActivity(intent); true
        } catch (e: ActivityNotFoundException) {
            Log.w(TAG, "Google Maps not installed", e); false
        }
    }

    private fun create(ctx: Context): TravelSource {
        val prefs = PreferenceManager.getDefaultSharedPreferences(ctx)
        val store = TravelPrefs(prefs)
        val clock = Clock.systemDefaultZone()
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

        val inputs: StateFlow<TravelInputs> = combine(HubServices.drive.state, HubServices.nav.step) { d, n ->
            TravelInputs(
                here = if (d.hasFix && d.lat != null && d.lon != null) GeoPoint(d.lat, d.lon) else null,
                speedKmh = d.speedKmh, moving = d.moving, tripKm = d.tripKm, tripMinutes = d.tripMinutes,
                navRemainingKm = n?.remainingKm, navEta = n?.eta,
            )
        }.stateIn(scope, SharingStarted.Eagerly, TravelInputs())

        val fuel = combine(HubServices.fuel.fills, HubServices.fuel.litersPer100, HubServices.trips.trips) { fills, l100, trips ->
            FuelInputs(
                litersPer100Log = l100,
                fills = fills.map(FuelFill::record),
                trips = trips.map(Trip::record),
                priceEgpPerL = Refuel.price(prefs, Refuel.lastGrade(prefs)),
            )
        }

        val cameras = HubServices.hazards.all.map { list ->
            list.filter { it.kind == HazardKind.CAMERA }.map { Poi(StopKind.CAMERA, null, GeoPoint(it.lat, it.lon), it.limitKmh) }
        }

        val engine = TravelEngine(
            clock = clock, scope = scope, inputs = inputs, fuel = fuel, config = store::config,
            fetch = ::http, label = { p -> placeName(ctx, p) }, cameras = cameras,
            onStarted = { plan ->
                plan.destination?.let { store.remember(it) }
                store.setActive(plan.destination, clock.millis())
                if (store.config().autoDua) scope.launch(Dispatchers.Main) { sayTravelDua(ctx, prefs) }
            },
        )
        val source = object : TravelSource by engine {
            override fun end() {
                store.setActive(null, clock.millis())
                engine.end()
            }
        }
        // Resume a trip the phone was in the middle of (reconnect after a stop, app restart).
        store.active(clock.millis())?.let { source.start(it) }
        return source
    }

    /** The travel dua once per drive (same player, source and voice setting as Welcome). */
    private fun sayTravelDua(ctx: Context, prefs: android.content.SharedPreferences) {
        val w = Ws2Prefs.read(prefs)
        if (!w.duaVoice) return
        DuaPlayer.playOncePerDrive(ctx, w.duaFile, w.duaTrimStartMs, w.duaTrimEndMs, bundled = w.duaBundled, lineStartsMs = w.lineStartsMs)
    }

    private suspend fun http(r: HttpRequest): String = withContext(Dispatchers.IO) {
        val c = URL(r.url).openConnection() as HttpURLConnection
        try {
            c.connectTimeout = 10_000
            c.readTimeout = 45_000
            c.setRequestProperty("User-Agent", TRAVEL_USER_AGENT)
            if (r.form != null) {
                c.requestMethod = "POST"
                c.doOutput = true
                c.setRequestProperty("Content-Type", "application/x-www-form-urlencoded; charset=utf-8")
                c.outputStream.use { it.write(r.form.toByteArray(Charsets.UTF_8)) }
            }
            check(c.responseCode == 200) { "HTTP ${c.responseCode}" }
            c.inputStream.bufferedReader().use { it.readText() }
        } finally {
            c.disconnect()
        }
    }

    @Suppress("DEPRECATION") // the listener form needs API 33; this already runs off the main thread
    private suspend fun placeName(ctx: Context, p: GeoPoint): String? = withContext(Dispatchers.IO) {
        if (!Geocoder.isPresent()) return@withContext null
        val a = Geocoder(ctx, Locale("ar")).getFromLocation(p.lat, p.lon, 1)?.firstOrNull() ?: return@withContext null
        a.locality ?: a.subAdminArea ?: a.adminArea
    }

    /** Phone-side search by name (settings screen): up to [max] places. */
    @Suppress("DEPRECATION")
    suspend fun search(ctx: Context, query: String, max: Int = 4): List<Place> = withContext(Dispatchers.IO) {
        if (query.isBlank() || !Geocoder.isPresent()) return@withContext emptyList()
        runCatching {
            Geocoder(ctx, Locale("ar")).getFromLocationName(query, max).orEmpty().map { a ->
                val name = listOfNotNull(a.featureName, a.locality).distinct().joinToString("، ").ifBlank { query }
                Place(name, GeoPoint(a.latitude, a.longitude))
            }
        }.getOrElse { Log.w(TAG, "Geocoder search failed", it); emptyList() }
    }
}

private fun FuelFill.record() = FillRecord(atMs, liters, full)
private fun Trip.record() = TripRecord(startMs, km)
