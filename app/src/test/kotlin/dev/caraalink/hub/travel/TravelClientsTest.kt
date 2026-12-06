package dev.caraalink.hub.travel

import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import java.net.URLDecoder

/** OSRM, Overpass and Open-Meteo requests and fixture answers. Robolectric because org.json is only stubbed on the JVM. */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [34])
class TravelClientsTest {
    private fun fixture(name: String) = javaClass.getResource("/fixtures/travel/$name")!!.readText()
    private val route get() = OsrmClient.parse(fixture("osrm_cairo_alex.json"))!!

    @Test fun osrm_request_and_route() {
        val req = OsrmClient.request(GeoPoint(30.0444, 31.2357), GeoPoint(31.2001, 29.9187))
        assertEquals(
            "https://router.project-osrm.org/route/v1/driving/31.23570,30.04440;29.91870,31.20010" +
                "?overview=full&geometries=polyline&alternatives=false&steps=false",
            req.url,
        )
        assertNull(req.form)
        val r = route
        assertEquals(RouteKind.ROAD, r.kind)
        assertEquals(97, r.points.size)
        assertEquals(30.0444, r.start.lat, 1e-5)
        assertEquals(29.9187, r.end.lon, 1e-5)
        assertEquals(201_746.4, r.lengthM, 1.0)
        assertEquals(9_640.5, r.durationS, 0.0)
        assertNull(OsrmClient.parse("""{"code":"NoRoute","routes":[]}"""))
        assertNull(OsrmClient.parse("<html>busy</html>"))
    }

    @Test fun overpass_query_covers_the_corridor() {
        val req = OverpassClient.request(route)
        assertEquals("https://overpass-api.de/api/interpreter", req.url)
        val q = URLDecoder.decode(req.form!!.removePrefix("data="), "UTF-8")
        assertTrue(q.startsWith("[out:json]"))
        assertTrue(q.contains("""nwr["amenity"="fuel"](around:700,30.04440,31.23570,"""))
        assertTrue(q.contains("""node["highway"="speed_camera"](around:60,"""))
        assertTrue(q.trimEnd().endsWith("out center tags;"))
    }

    @Test fun overpass_answer_placed_on_the_route() {
        val pois = OverpassClient.parse(fixture("overpass_cairo_alex.json"))!!
        // 10 elements: one without tags and one relation without coordinates are skipped.
        assertEquals(8, pois.size)
        val stops = OverpassClient.onRoute(route, pois)
        // Far-away station dropped; the station mapped twice (node + area) kept once.
        assertEquals(listOf(StopKind.CAMERA, StopKind.FUEL, StopKind.CAMERA, StopKind.REST, StopKind.FUEL, StopKind.REST), stops.map { it.kind })
        assertEquals("وطنية", stops[1].name)
        assertEquals("موبيل", stops[4].name)
        assertEquals(100, stops[0].limitKmh)
        assertNull(stops[2].limitKmh)
        assertTrue(stops.zipWithNext().all { (a, b) -> a.alongM <= b.alongM })
        assertTrue(stops.none { it.name == "Far" })
        assertNull(OverpassClient.parse("""{"remark":"runtime error"}"""))
    }

    @Test fun open_meteo_for_several_places() {
        val pts = listOf(GeoPoint(30.0, 31.0), GeoPoint(30.3, 30.6))
        val url = RoadWeatherClient.request(pts).url
        assertTrue(url, url.startsWith("https://api.open-meteo.com/v1/forecast?latitude=30.0000,30.3000&longitude=31.0000,30.6000"))
        assertTrue(url.contains("visibility") && url.contains("timeformat=unixtime"))
        val series = RoadWeatherClient.parse(fixture("open_meteo_route.json"))!!
        assertEquals(4, series.size)
        val t0 = 1_796_428_800_000L // 2026-12-05 00:00 UTC
        val i = series[2].nearest(t0 + 10 * 3_600_000L + 20 * 60_000L)
        assertEquals(10, i)
        assertEquals(45, series[2].code[i])
        assertEquals(600.0, series[2].visibilityM[i]!!, 0.0)
        assertNull(series[1].visibilityM[10])
        assertEquals(-1, series[0].nearest(t0 - 5 * 3_600_000L))
        // A single place comes back as one object, not a list.
        assertEquals(1, RoadWeatherClient.parse(fixture("open_meteo_single.json"))!!.size)
        assertNull(RoadWeatherClient.parse("""{"error":true,"reason":"bad"}"""))
        assertNotNull(series[3].rainChance[0])
    }

    @Test fun sky_from_code_and_visibility() {
        assertEquals(RoadSky.CLEAR, RoadWeatherClient.skyOf(0, 24_000.0))
        assertEquals(RoadSky.PARTLY, RoadWeatherClient.skyOf(2, null))
        assertEquals(RoadSky.CLOUDY, RoadWeatherClient.skyOf(3, null))
        assertEquals(RoadSky.FOG, RoadWeatherClient.skyOf(45, null))
        assertEquals(RoadSky.FOG, RoadWeatherClient.skyOf(1, 600.0))
        assertEquals(RoadSky.RAIN, RoadWeatherClient.skyOf(61, 600.0))
        assertEquals(RoadSky.STORM, RoadWeatherClient.skyOf(95, null))
        assertTrue(RoadWeatherClient.isWarning(RoadSky.FOG))
        assertTrue(!RoadWeatherClient.isWarning(RoadSky.PARTLY))
    }
}
