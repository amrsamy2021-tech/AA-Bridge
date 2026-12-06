package dev.caraalink.hub.travel

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import java.time.Clock

/**
 * The plan behind a running trip: destination, route, stops and road weather, as fetched.
 * Everything time- or position-dependent is worked out from it by [TravelPlanner.view].
 */
data class TravelPlan(
    val destination: Place?,
    val origin: GeoPoint?,
    val route: Route? = null,
    val routeState: LoadState = LoadState.LOADING,
    val routedAtMs: Long = 0,
    val stops: List<RouteStop> = emptyList(),
    val stopsState: LoadState = LoadState.LOADING,
    val weather: List<RoadWeather> = emptyList(),
    val weatherState: LoadState = LoadState.LOADING,
    val weatherAtMs: Long = 0,
    val autoStarted: Boolean = false,
    /** Maps' km left when a Maps-only trip started, for its progress bar. */
    val navStartKm: Float? = null,
)

/** Pure view maths for a plan and the car's state (U-TR-1). */
object TravelPlanner {
    /** Closer than this to the destination, parked: arrived. */
    const val ARRIVED_M = 300.0

    fun view(plan: TravelPlan, input: TravelInputs, fuel: FuelInputs, cfg: TravelConfig, extraCameras: List<RouteStop>, nowMs: Long): TravelView {
        val use = TravelMath.consumption(fuel.litersPer100Log, cfg.fallbackLitersPer100)
        val tankL = TravelMath.tankLiters(fuel.fills, fuel.trips, input.tripKm, cfg.tankLiters, use.litersPer100)
        val route = plan.route
        val stops = mergeCameras(plan.stops, extraCameras)
        val hereGeom = if (route != null && input.here != null) RouteMath.project(route, input.here).alongM else 0.0
        val hereM = route?.let { RouteMath.roadM(it, hereGeom) } ?: 0.0
        val remainingM: Double? = when {
            route != null -> (route.lengthM - hereM).coerceAtLeast(0.0)
            input.navRemainingKm != null -> input.navRemainingKm * 1000.0
            else -> null
        }
        val speed = TravelMath.speedMps(route?.speedMps ?: TravelMath.DEFAULT_SPEED_MPS, input.tripKm, input.tripMinutes)
        val minutes = remainingM?.let { TravelMath.minutes(it, speed) }
        val fuelL = remainingM?.let { TravelMath.litersFor(it / 1000, use.litersPer100) }
        val progress = when {
            route != null -> (hereM / route.lengthM).toFloat()
            remainingM != null && plan.navStartKm != null && plan.navStartKm > 0 ->
                (1 - remainingM / 1000 / plan.navStartKm).toFloat()
            else -> 0f
        }.coerceIn(0f, 1f)
        val haveStops = route != null && (plan.stopsState == LoadState.READY || extraCameras.isNotEmpty())
        return TravelView(
            destination = plan.destination,
            originLabel = plan.origin?.let { TravelMath.nearestPlace(it, TravelPlaces.EGYPT)?.name },
            route = route,
            routeState = if (plan.destination == null) LoadState.READY else plan.routeState,
            hereM = hereM,
            progress = progress,
            remainingKm = remainingM?.div(1000),
            remainingMin = minutes,
            arrivalMs = if (route != null && minutes != null) nowMs + minutes * 60_000L else null,
            navEta = input.navEta,
            consumption = use,
            fuelLiters = fuelL,
            costEgp = fuelL?.let { TravelMath.cost(it, fuel.priceEgpPerL) },
            tankPercent = tankL?.let { TravelMath.percent(it, cfg.tankLiters) },
            camerasAhead = if (haveStops) TravelMath.camerasAhead(stops, hereM) else null,
            fuel = if (route != null && remainingM != null) {
                TravelMath.fuelAdvice(stops, hereM, remainingM, speed, tankL, cfg.tankLiters, use.litersPer100, cfg.reservePercent)
            } else null,
            rest = if (route != null && remainingM != null) TravelMath.restAdvice(stops, hereM, remainingM, speed, input.tripMinutes) else null,
            weather = plan.weather.filter { it.alongM >= hereGeom - 5_000 || it === plan.weather.lastOrNull() },
            weatherState = plan.weatherState,
            stops = stops,
            stopsState = plan.stopsState,
            autoStarted = plan.autoStarted,
            arrived = remainingM != null && remainingM < ARRIVED_M && !input.moving,
        )
    }

    /** Adds the user's and region cameras (Road safety, WS7) that OSM along the route did not already have. */
    fun mergeCameras(stops: List<RouteStop>, extra: List<RouteStop>): List<RouteStop> {
        val cams = stops.filter { it.kind == StopKind.CAMERA }
        val add = extra.filter { e -> cams.none { kotlin.math.abs(it.alongM - e.alongM) < 150 } }
        return if (add.isEmpty()) stops else (stops + add).sortedBy { it.alongM }
    }
}

/**
 * Runs travel mode: plans the route (OSRM, straight line when offline), finds stops (Overpass) and the
 * weather at each place for the hour the car gets there (Open-Meteo), keeps the weather fresh, reroutes
 * when the car leaves the route, and starts on its own when Maps navigates a long way.
 * All I/O goes through [fetch]; [label] names a place (Geocoder) when no bundled place is near.
 */
class TravelEngine(
    private val clock: Clock,
    private val scope: CoroutineScope,
    private val inputs: StateFlow<TravelInputs>,
    fuel: Flow<FuelInputs>,
    private val config: () -> TravelConfig,
    private val fetch: suspend (HttpRequest) -> String,
    private val label: suspend (GeoPoint) -> String? = { null },
    /** Cameras from the road-safety store (OSM region + user-added), as points. */
    cameras: Flow<List<Poi>> = flowOf(emptyList()),
    /** Called when a trip starts (travel dua). */
    private val onStarted: (TravelPlan) -> Unit = {},
) : TravelSource {

    private val plan = MutableStateFlow<TravelPlan?>(null)
    private var planJob: Job? = null
    private var weatherJob: Job? = null

    private val extraCameras = combine(plan, cameras) { p, cams ->
        val r = p?.route ?: return@combine emptyList()
        OverpassClient.onRoute(r, cams.map { it.copy(kind = StopKind.CAMERA) })
    }

    override val state: StateFlow<TravelState> =
        combine(plan, inputs, fuel, extraCameras) { p, i, f, cams ->
            if (p == null) TravelState.Idle
            else TravelState.Active(TravelPlanner.view(p, i, f, config(), cams, clock.millis()))
        }.stateIn(scope, SharingStarted.Eagerly, TravelState.Idle)

    init {
        scope.launch { watch() }
    }

    override fun start(destination: Place) {
        val p = TravelPlan(destination, inputs.value.here)
        begin(p)
        planJob = scope.launch { planTrip(destination) }
    }

    override fun end() {
        planJob?.cancel()
        weatherJob?.cancel()
        plan.value = null
    }

    private fun begin(p: TravelPlan) {
        planJob?.cancel()
        weatherJob?.cancel()
        plan.value = p
        onStarted(p)
    }

    /** Route, then stops, then weather. Each step that fails leaves the others working. */
    private suspend fun planTrip(destination: Place, from: GeoPoint? = null) {
        val here = from ?: inputs.value.here ?: withTimeoutOrNull(FIX_WAIT_MS) { inputs.first { it.here != null } }?.here
        if (here == null) {
            plan.update { it?.copy(routeState = LoadState.OFFLINE, stopsState = LoadState.OFFLINE, weatherState = LoadState.OFFLINE) }
            return
        }
        plan.update { it?.copy(origin = it.origin ?: here) }
        val road = runCatching { OsrmClient.parse(fetch(OsrmClient.request(here, destination.point))) }.getOrNull()
        val route = road ?: RouteMath.straightLine(here, destination.point)
        plan.update {
            it?.copy(route = route, routeState = if (road != null) LoadState.READY else LoadState.OFFLINE, routedAtMs = clock.millis())
        }
        val pois = runCatching { OverpassClient.parse(fetch(OverpassClient.request(route))) }.getOrNull()
        plan.update {
            it?.copy(
                stops = pois?.let { p -> OverpassClient.onRoute(route, p) } ?: emptyList(),
                stopsState = if (pois != null) LoadState.READY else LoadState.OFFLINE,
            )
        }
        weatherJob?.cancel()
        weatherJob = scope.launch {
            while (true) {
                refreshWeather()
                delay(WEATHER_EVERY_MS)
            }
        }
    }

    private suspend fun refreshWeather() {
        val p = plan.value ?: return
        val route = p.route ?: return
        val i = inputs.value
        val hereGeom = i.here?.let { RouteMath.project(route, it).alongM } ?: 0.0
        val speed = TravelMath.speedMps(route.speedMps, i.tripKm, i.tripMinutes)
        val at = TravelMath.weatherPoints(route, hereGeom, speed)
        val points = at.map { RouteMath.pointAt(route, it.first) }
        val series = runCatching { RoadWeatherClient.parse(fetch(RoadWeatherClient.request(points))) }.getOrNull()
        if (series == null || series.size != points.size) {
            plan.update { it?.copy(weatherState = if (it.weather.isEmpty()) LoadState.OFFLINE else it.weatherState) }
            return
        }
        val now = clock.millis()
        val list = at.indices.mapNotNull { k ->
            val eta = now + at[k].second * 60_000L
            val h = series[k]
            val idx = h.nearest(eta).takeIf { it >= 0 } ?: return@mapNotNull null
            val temp = h.tempC[idx] ?: return@mapNotNull null
            val name = TravelMath.nearestPlace(points[k], TravelPlaces.EGYPT)?.name ?: runCatching { label(points[k]) }.getOrNull()
            RoadWeather(at[k].first, points[k], name, eta, Math.round(temp).toInt(), h.code[idx] ?: 0, h.visibilityM[idx], h.rainChance[idx])
        }
        plan.update { it?.copy(weather = list, weatherState = LoadState.READY, weatherAtMs = now) }
    }

    /** Reroute when off the road route for a while, Maps auto-start, and Maps-only end. */
    private suspend fun watch() {
        var offCount = 0
        var navGoneAtMs: Long? = null
        var dismissedNav = false
        inputs.collect { i ->
            val p = plan.value
            val now = clock.millis()
            // Auto-start: Maps is navigating far, nothing running, not already ended for this navigation.
            if (i.navRemainingKm == null) {
                dismissedNav = false
            } else if (p == null && !dismissedNav && config().autoStart && i.navRemainingKm >= config().autoKm) {
                dismissedNav = true
                begin(TravelPlan(null, i.here, routeState = LoadState.READY, stopsState = LoadState.READY,
                    weatherState = LoadState.READY, autoStarted = true, navStartKm = i.navRemainingKm))
                return@collect
            }
            if (p == null) return@collect
            // A Maps-only trip ends a while after Maps stops navigating.
            if (p.destination == null) {
                if (i.navRemainingKm != null) navGoneAtMs = null
                else if ((navGoneAtMs ?: now.also { navGoneAtMs = it }) + NAV_GRACE_MS <= now) { end(); navGoneAtMs = null }
                return@collect
            }
            val route = p.route ?: return@collect
            val here = i.here ?: return@collect
            if (route.kind != RouteKind.ROAD) return@collect
            val off = RouteMath.project(route, here).offsetM > OFF_ROUTE_M
            offCount = if (off) offCount + 1 else 0
            if (offCount >= OFF_ROUTE_FIXES && now - p.routedAtMs >= REROUTE_EVERY_MS) {
                offCount = 0
                plan.update { it?.copy(routedAtMs = now) }
                planJob?.cancel()
                planJob = scope.launch { planTrip(p.destination, here) }
            }
        }
    }

    companion object {
        const val FIX_WAIT_MS = 30_000L
        const val WEATHER_EVERY_MS = 30 * 60_000L
        const val OFF_ROUTE_M = 1_500.0
        const val OFF_ROUTE_FIXES = 5
        const val REROUTE_EVERY_MS = 3 * 60_000L
        const val NAV_GRACE_MS = 3 * 60_000L
    }
}
