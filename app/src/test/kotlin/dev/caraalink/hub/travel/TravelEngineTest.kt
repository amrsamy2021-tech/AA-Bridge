package dev.caraalink.hub.travel

import androidx.test.ext.junit.runners.AndroidJUnit4
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import java.io.IOException
import java.time.Clock
import java.time.Instant
import java.time.ZoneId
import java.time.ZoneOffset

/** The travel engine end to end with recorded answers: plan, offline fallbacks, Maps auto-start, reroute. */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [34])
@OptIn(ExperimentalCoroutinesApi::class)
class TravelEngineTest {
    private fun fixture(name: String) = javaClass.getResource("/fixtures/travel/$name")!!.readText()
    private val cairo = GeoPoint(30.0444, 31.2357)
    private val alex = TravelPlaces.EGYPT.first { it.name == "الإسكندرية" }

    /** 2026-12-05 10:00 UTC, inside the weather fixture's 72 hours. */
    private class MutableClock(var now: Instant = Instant.parse("2026-12-05T10:00:00Z")) : Clock() {
        override fun getZone(): ZoneId = ZoneOffset.UTC
        override fun withZone(zone: ZoneId?): Clock = this
        override fun instant(): Instant = now
    }

    private class Net(private val answers: Map<String, () -> String>) {
        val calls = mutableListOf<HttpRequest>()
        suspend fun fetch(r: HttpRequest): String {
            calls += r
            val key = answers.keys.firstOrNull { r.url.contains(it) } ?: throw IOException("offline")
            return answers.getValue(key)()
        }
    }

    private fun online() = Net(mapOf(
        "project-osrm" to { fixture("osrm_cairo_alex.json") },
        "overpass" to { fixture("overpass_cairo_alex.json") },
        "open-meteo" to { fixture("open_meteo_route.json") },
    ))

    private fun TestScope.engine(
        net: Net, input: MutableStateFlow<TravelInputs>, cfg: TravelConfig = TravelConfig(),
        fuel: FuelInputs = FuelInputs(litersPer100Log = 8f, fills = listOf(FillRecord(1, 50f, true)), priceEgpPerL = 19.25f),
        started: MutableList<TravelPlan> = mutableListOf(), clock: Clock = MutableClock(),
    ) = TravelEngine(clock, backgroundScope, input, MutableStateFlow(fuel), { cfg }, net::fetch, onStarted = { started += it })

    private fun TravelEngine.view() = (state.value as TravelState.Active).view

    @Test fun plans_route_stops_and_weather() = runTest {
        val net = online()
        val input = MutableStateFlow(TravelInputs(here = cairo, tripKm = 0f))
        val started = mutableListOf<TravelPlan>()
        val e = engine(net, input, started = started)
        runCurrent()
        assertEquals(TravelState.Idle, e.state.value)
        e.start(alex)
        runCurrent()
        val v = e.view()
        assertEquals(1, started.size)
        assertEquals(LoadState.READY, v.routeState)
        assertEquals(LoadState.READY, v.stopsState)
        assertEquals(LoadState.READY, v.weatherState)
        assertEquals("القاهرة", v.originLabel)
        assertEquals(201.7, v.remainingKm!!, 0.1)
        // 9640 s router time = 161 min; nothing driven yet so no blending.
        assertEquals(161, v.remainingMin)
        assertEquals(16.1, v.fuelLiters!!, 0.1)
        assertEquals(16.14 * 19.25, v.costEgp!!, 1.0)
        assertEquals(2, v.camerasAhead)
        assertEquals("وطنية", v.fuel!!.stop.name)
        assertFalse(v.fuel!!.due)
        assertEquals(100, v.tankPercent)
        assertNotNull(v.rest)
        assertEquals(4, v.weather.size)
        assertEquals("القاهرة", v.weather.first().label)
        assertEquals("الإسكندرية", v.weather.last().label)
        assertEquals(RoadSky.FOG, v.weather[2].sky)
        assertEquals(3, net.calls.size)
        assertNotNull(v.arrivalMs)
    }

    @Test fun offline_falls_back_to_a_straight_line_without_stops() = runTest {
        val net = Net(emptyMap())
        val input = MutableStateFlow(TravelInputs(here = cairo))
        val e = engine(net, input)
        e.start(alex)
        runCurrent()
        val v = e.view()
        assertEquals(RouteKind.STRAIGHT, v.route!!.kind)
        assertEquals(LoadState.OFFLINE, v.routeState)
        assertEquals(LoadState.OFFLINE, v.stopsState)
        assertEquals(LoadState.OFFLINE, v.weatherState)
        assertNull(v.fuel)
        assertNull(v.camerasAhead)
        assertTrue(v.remainingKm!! > 200)
    }

    @Test fun waits_for_a_fix_before_routing() = runTest {
        val net = online()
        val input = MutableStateFlow(TravelInputs(here = null))
        val e = engine(net, input)
        e.start(alex)
        runCurrent()
        assertEquals(LoadState.LOADING, e.view().routeState)
        input.value = TravelInputs(here = cairo)
        runCurrent()
        assertEquals(LoadState.READY, e.view().routeState)
    }

    @Test fun progress_and_remaining_follow_the_car() = runTest {
        val input = MutableStateFlow(TravelInputs(here = cairo))
        val e = engine(online(), input)
        e.start(alex)
        runCurrent()
        val half = RouteMath.pointAt(e.view().route!!, e.view().route!!.geometryM / 2)
        input.value = TravelInputs(here = half, moving = true, tripKm = 100f, tripMinutes = 75f)
        runCurrent()
        val v = e.view()
        assertEquals(0.5f, v.progress, 0.01f)
        assertEquals(100.9, v.remainingKm!!, 0.5)
        // Behind us now: the Wataniya station and the first camera.
        assertEquals(1, v.camerasAhead)
        assertTrue(v.fuel == null || v.fuel!!.stop.alongM > v.hereM)
    }

    @Test fun auto_starts_from_maps_and_ends_after_maps_stops() = runTest {
        val clock = MutableClock()
        val input = MutableStateFlow(TravelInputs(here = cairo))
        val started = mutableListOf<TravelPlan>()
        val e = engine(online(), input, started = started, clock = clock)
        runCurrent()
        input.value = TravelInputs(here = cairo, navRemainingKm = 60f)
        runCurrent()
        assertEquals(TravelState.Idle, e.state.value) // under 80 km
        input.value = TravelInputs(here = cairo, navRemainingKm = 210f, navEta = "12:41")
        runCurrent()
        var v = e.view()
        assertTrue(v.mapsOnly)
        assertTrue(v.autoStarted)
        assertEquals(210.0, v.remainingKm!!, 0.01)
        assertEquals("12:41", v.navEta)
        assertEquals(1, started.size)
        input.value = TravelInputs(here = cairo, navRemainingKm = 105f, navEta = "12:41")
        runCurrent()
        v = e.view()
        assertEquals(0.5f, v.progress, 0.001f)
        // Maps stops: kept through a short gap, ended after the grace period.
        input.value = TravelInputs(here = cairo, navRemainingKm = null)
        runCurrent()
        assertTrue(e.state.value is TravelState.Active)
        clock.now = clock.now.plusMillis(TravelEngine.NAV_GRACE_MS)
        input.value = TravelInputs(here = cairo, speedKmh = 1f)
        runCurrent()
        assertEquals(TravelState.Idle, e.state.value)
    }

    @Test fun ending_a_maps_trip_by_hand_does_not_restart_it() = runTest {
        val input = MutableStateFlow(TravelInputs(here = cairo, navRemainingKm = 210f))
        val e = engine(online(), input)
        runCurrent()
        assertTrue(e.state.value is TravelState.Active)
        e.end()
        input.value = TravelInputs(here = cairo, navRemainingKm = 209f)
        runCurrent()
        assertEquals(TravelState.Idle, e.state.value)
    }

    @Test fun auto_start_off_in_settings() = runTest {
        val input = MutableStateFlow(TravelInputs(here = cairo, navRemainingKm = 210f))
        val e = engine(online(), input, cfg = TravelConfig(autoStart = false))
        runCurrent()
        assertEquals(TravelState.Idle, e.state.value)
    }

    @Test fun reroutes_after_leaving_the_route() = runTest {
        val clock = MutableClock()
        val net = online()
        val input = MutableStateFlow(TravelInputs(here = cairo))
        val e = engine(net, input, clock = clock)
        e.start(alex)
        runCurrent()
        assertEquals(1, net.calls.count { it.url.contains("osrm") })
        clock.now = clock.now.plusSeconds(TravelEngine.REROUTE_EVERY_MS / 1000)
        val off = GeoPoint(29.8, 31.0) // ~27 km south of the road
        repeat(TravelEngine.OFF_ROUTE_FIXES) { k ->
            input.value = TravelInputs(here = off, speedKmh = 80f + k)
            runCurrent()
        }
        assertEquals(2, net.calls.count { it.url.contains("osrm") })
        assertTrue(net.calls.last { it.url.contains("osrm") }.url.contains("31.00000,29.80000"))
    }

    @Test fun weather_refreshes_every_half_hour() = runTest {
        val net = online()
        val e = engine(net, MutableStateFlow(TravelInputs(here = cairo)))
        e.start(alex)
        runCurrent()
        assertEquals(1, net.calls.count { it.url.contains("open-meteo") })
        advanceTimeBy(TravelEngine.WEATHER_EVERY_MS + 1)
        assertEquals(2, net.calls.count { it.url.contains("open-meteo") })
        e.end()
        advanceTimeBy(TravelEngine.WEATHER_EVERY_MS * 3)
        assertEquals(2, net.calls.count { it.url.contains("open-meteo") })
    }

    @Test fun default_tank_is_the_baic_x3_40_l() {
        assertEquals(40f, TravelConfig().tankLiters)
    }

    @Test fun low_tank_marks_the_fuel_stop_due() = runTest {
        // 40 L tank (BAIC X3). Last full fill, then 300 GPS km: 40 - 24 = 16 L, 201 km needs 16 L, leaving 0 L < 20 % of 40.
        val fuel = FuelInputs(8f, listOf(FillRecord(1, 50f, true)), listOf(TripRecord(2, 300f)), 19.25f)
        val e = engine(online(), MutableStateFlow(TravelInputs(here = cairo)), fuel = fuel)
        e.start(alex)
        runCurrent()
        val v = e.view()
        assertEquals(40, v.tankPercent)
        assertTrue(v.fuel!!.due)
    }
}
