package dev.caraalink.hub.travel

import kotlinx.coroutines.flow.StateFlow

/** What the car reports, reduced to what travel mode needs (mapped from DriveState and NavStep). */
data class TravelInputs(
    val here: GeoPoint? = null,
    val speedKmh: Float = 0f,
    val moving: Boolean = false,
    /** GPS km and minutes of the current drive; a stop of 10+ min starts a new one (WS1 trip recorder). */
    val tripKm: Float = 0f,
    val tripMinutes: Float = 0f,
    /** Google Maps navigation: km left and arrival clock text, when it is navigating. */
    val navRemainingKm: Float? = null,
    val navEta: String? = null,
)

/** Fuel log and price, mapped from FuelRepo / TripRepo / settings. */
data class FuelInputs(
    val litersPer100Log: Float? = null,
    val fills: List<FillRecord> = emptyList(),
    val trips: List<TripRecord> = emptyList(),
    val priceEgpPerL: Float = 19.25f,
)

/** The user's travel settings (phone, TravelPrefs). */
data class TravelConfig(
    val autoStart: Boolean = true,
    val autoKm: Int = 80,
    val fallbackLitersPer100: Float = 8f,
    val tankLiters: Float = 40f,
    val reservePercent: Int = 20,
    val autoDua: Boolean = true,
)

enum class LoadState { LOADING, READY, OFFLINE }

/** Everything the travel screen shows. Numbers are null while unknown. */
data class TravelView(
    val destination: Place?,
    /** Short name of where the trip started, when it is near a known place. */
    val originLabel: String?,
    val route: Route?,
    val routeState: LoadState,
    /** Road metres from the start to the car (0 before the first fix on the route). */
    val hereM: Double,
    val progress: Float,
    val remainingKm: Double?,
    val remainingMin: Int?,
    /** Expected arrival; null when only Maps' own text is known ([navEta]). */
    val arrivalMs: Long?,
    val navEta: String?,
    val consumption: Consumption,
    val fuelLiters: Double?,
    val costEgp: Double?,
    val tankPercent: Int?,
    val camerasAhead: Int?,
    val fuel: StopAdvice?,
    val rest: StopAdvice?,
    val weather: List<RoadWeather>,
    val weatherState: LoadState,
    val stops: List<RouteStop>,
    val stopsState: LoadState,
    val autoStarted: Boolean,
    val arrived: Boolean,
) {
    /** Started from Maps without a picked destination: Maps' numbers only, no stops or weather. */
    val mapsOnly: Boolean get() = destination == null
}

sealed interface TravelState {
    data object Idle : TravelState
    data class Active(val view: TravelView) : TravelState
}

/** Travel mode as the car screens see it. */
interface TravelSource {
    val state: StateFlow<TravelState>
    /** Plans a trip to [destination] from where the car is now (replaces a running one). */
    fun start(destination: Place)
    fun end()
}
