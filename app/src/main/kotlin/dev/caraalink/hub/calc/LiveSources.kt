package dev.caraalink.hub.calc

import dev.caraalink.hub.core.PrayerDay
import dev.caraalink.hub.core.PrayerSource
import dev.caraalink.hub.core.PrayerTime
import dev.caraalink.hub.core.Weather
import dev.caraalink.hub.core.WeatherSource
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.time.Clock
import java.time.Duration
import java.time.LocalDate
import java.time.ZonedDateTime
import java.util.Locale

/** A place on earth; where prayer times and weather are worked out for. */
data class LatLon(val lat: Double, val lon: Double) {
    companion object { val CAIRO = LatLon(30.0444, 31.2357) }
}

/**
 * Live prayer times: recomputed every minute (and when the place moves by more than ~10 km), so `next`
 * rolls over at each prayer. [onPrayerTime] fires once when a prayer's time arrives (adhan hook).
 */
class LivePrayerSource(
    private val clock: Clock,
    private val location: () -> LatLon,
    private val hijriOffset: () -> Int,
    private val locale: () -> Locale = { Locale.getDefault() },
    private val onPrayerTime: (PrayerTime) -> Unit = {},
) : PrayerSource {
    private val _today = MutableStateFlow<PrayerDay?>(null)
    private val _next = MutableStateFlow<PrayerTime?>(null)
    override val today: StateFlow<PrayerDay?> = _today.asStateFlow()
    override val next: StateFlow<PrayerTime?> = _next.asStateFlow()

    private var job: Job? = null
    private var lastPlace: LatLon? = null
    private var lastDate: LocalDate? = null

    init { update() }

    /** Recomputes now; returns the prayer whose time just arrived, if any. */
    fun update(): PrayerTime? {
        val now = ZonedDateTime.now(clock)
        val place = location()
        val moved = lastPlace?.let { kotlin.math.abs(it.lat - place.lat) + kotlin.math.abs(it.lon - place.lon) > 0.1 } ?: true
        if (moved || lastDate != now.toLocalDate() || _today.value == null) {
            _today.value = PrayerCalc.day(now.toLocalDate(), place.lat, place.lon, now.zone, hijriOffset(), locale())
            lastPlace = place
            lastDate = now.toLocalDate()
        }
        val before = _next.value
        val next = PrayerCalc.next(now, place.lat, place.lon)
        _next.value = next
        // The previous "next" is now in the past: its time has come.
        return before?.takeIf { it != next && !it.at.isAfter(now) && Duration.between(it.at, now).toMinutes() < 2 }
    }

    fun start(scope: CoroutineScope) {
        if (job?.isActive == true) return
        job = scope.launch {
            while (isActive) {
                update()?.let(onPrayerTime)
                delay(60_000L - clock.millis() % 60_000L + 50)
            }
        }
    }

    fun stop() { job?.cancel(); job = null }
}

/** Where the last forecast is kept between runs (SharedPreferences in the app, memory in tests). */
interface WeatherCache { fun load(): Weather?; fun save(w: Weather) }

class MemoryWeatherCache(private var value: Weather? = null) : WeatherCache {
    override fun load() = value
    override fun save(w: Weather) { value = w }
}

/**
 * Live weather: shows the cached forecast at once, fetches a new one when it is 30 minutes old.
 * Offline (fetch throws or returns garbage) the last value stays, with its original [Weather.fetchedAtMs]
 * so the screen can say how old it is (U-WX-1).
 */
class LiveWeatherSource(
    private val clock: Clock,
    private val cache: WeatherCache,
    private val location: () -> LatLon,
    private val city: (LatLon) -> String? = { null },
    private val fetch: suspend (url: String) -> String,
    private val scope: CoroutineScope,
) : WeatherSource {
    private val _weather = MutableStateFlow(cache.load())
    override val weather: StateFlow<Weather?> = _weather.asStateFlow()
    private var job: Job? = null
    private var refreshing: Job? = null

    override fun refresh() {
        if (refreshing?.isActive == true) return
        refreshing = scope.launch { refreshNow() }
    }

    /** One fetch attempt. True when a new forecast came in. */
    suspend fun refreshNow(): Boolean {
        val place = location()
        val body = runCatching { fetch(WeatherClient.url(place.lat, place.lon)) }.getOrNull() ?: return false
        val name = runCatching { city(place) }.getOrNull() ?: _weather.value?.city
        val w = WeatherClient.parse(body, name, clock.millis()) ?: return false
        _weather.value = w
        cache.save(w)
        return true
    }

    fun start() {
        if (job?.isActive == true) return
        job = scope.launch {
            while (isActive) {
                if (WeatherClient.isStale(_weather.value, clock.millis())) refreshNow()
                delay(60_000L)
            }
        }
    }

    fun stop() { job?.cancel(); job = null }
}
