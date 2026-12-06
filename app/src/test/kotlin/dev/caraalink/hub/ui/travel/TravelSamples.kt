package dev.caraalink.hub.ui.travel

import dev.caraalink.hub.travel.FillRecord
import dev.caraalink.hub.travel.FuelInputs
import dev.caraalink.hub.travel.GeoPoint
import dev.caraalink.hub.travel.LoadState
import dev.caraalink.hub.travel.OsrmClient
import dev.caraalink.hub.travel.OverpassClient
import dev.caraalink.hub.travel.Place
import dev.caraalink.hub.travel.RoadWeather
import dev.caraalink.hub.travel.RouteMath
import dev.caraalink.hub.travel.TravelConfig
import dev.caraalink.hub.travel.TravelInputs
import dev.caraalink.hub.travel.TravelPlan
import dev.caraalink.hub.travel.TravelPlanner
import dev.caraalink.hub.travel.TravelPlaces
import dev.caraalink.hub.travel.TravelSource
import dev.caraalink.hub.travel.TravelState
import dev.caraalink.hub.travel.TravelView
import dev.caraalink.hub.travel.TripRecord
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/** A travel source that shows what the test sets and records what the screen asks. */
class FixedTravelSource(view: TravelView? = null) : TravelSource {
    private val _state = MutableStateFlow<TravelState>(view?.let { TravelState.Active(it) } ?: TravelState.Idle)
    override val state: StateFlow<TravelState> = _state
    val started = mutableListOf<Place>()
    var ended = 0
    fun set(view: TravelView?) { _state.value = view?.let { TravelState.Active(it) } ?: TravelState.Idle }
    override fun start(destination: Place) { started += destination }
    override fun end() { ended++; _state.value = TravelState.Idle }
}

/** Cairo to Alexandria on the desert road (recorded OSRM/Overpass answers), a sixth of the way in. */
object TravelSamples {
    private fun fixture(name: String) = TravelSamples::class.java.getResource("/fixtures/travel/$name")!!.readText()

    fun active(nowMs: Long, tankKmSinceFull: Float = 310f): TravelView {
        val route = OsrmClient.parse(fixture("osrm_cairo_alex.json"))!!
        val stops = OverpassClient.onRoute(route, OverpassClient.parse(fixture("overpass_cairo_alex.json"))!!)
        val g = route.geometryM
        val weather = listOf(
            Triple(0.17, "القاهرة", 0 to 22), Triple(0.45, "وادي النطرون", 2 to 21),
            Triple(0.72, "العلمين", 45 to 19), Triple(1.0, "الإسكندرية", 61 to 18),
        ).mapIndexed { k, (f, name, ct) ->
            RoadWeather(g * f, RouteMath.pointAt(route, g * f), name, nowMs + k * 40 * 60_000L, ct.second, ct.first,
                if (ct.first == 45) 600.0 else 20_000.0, if (ct.first == 61) 70 else 0)
        }
        val plan = TravelPlan(
            destination = TravelPlaces.EGYPT.first { it.name == "الإسكندرية" }, origin = GeoPoint(30.0444, 31.2357),
            route = route, routeState = LoadState.READY, stops = stops, stopsState = LoadState.READY,
            weather = weather, weatherState = LoadState.READY,
        )
        val input = TravelInputs(here = RouteMath.pointAt(route, g * 0.17), speedKmh = 104f, moving = true, tripKm = 34f, tripMinutes = 28f)
        val fuel = FuelInputs(8f, listOf(FillRecord(1, 50f, true)), listOf(TripRecord(2, tankKmSinceFull)), 19.25f)
        return TravelPlanner.view(plan, input, fuel, TravelConfig(), emptyList(), nowMs)
    }

    /** Started by Google Maps (210 km left), no destination picked yet. */
    fun mapsOnly(nowMs: Long): TravelView = TravelPlanner.view(
        TravelPlan(null, GeoPoint(30.0444, 31.2357), routeState = LoadState.READY, stopsState = LoadState.READY,
            weatherState = LoadState.READY, autoStarted = true, navStartKm = 240f),
        TravelInputs(here = GeoPoint(30.06, 31.0), moving = true, navRemainingKm = 210f, navEta = "7:12"),
        FuelInputs(8f), TravelConfig(), emptyList(), nowMs,
    )
}
