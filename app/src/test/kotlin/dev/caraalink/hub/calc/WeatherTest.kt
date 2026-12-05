package dev.caraalink.hub.calc

import androidx.test.ext.junit.runners.AndroidJUnit4
import java.io.IOException
import java.time.ZoneId
import java.time.ZonedDateTime
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/** U-WX-1. Robolectric because org.json is only stubbed in plain JVM unit tests. */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [34])
@OptIn(ExperimentalCoroutinesApi::class)
class WeatherTest {
    private val body = javaClass.getResource("/fixtures/weather/open_meteo_cairo.json")!!.readText()
    private val t0 = ZonedDateTime.of(2026, 12, 5, 16, 30, 0, 0, ZoneId.of("Africa/Cairo"))

    @Test fun parses_open_meteo() {
        val w = WeatherClient.parse(body, "القاهرة", 1000L)!!
        assertEquals(21, w.tempC)
        assertEquals(2, w.code)
        assertEquals(23, w.maxC)
        assertEquals(14, w.minC)
        assertEquals("القاهرة", w.city)
        assertEquals(1000L, w.fetchedAtMs)
        assertNull(WeatherClient.parse("<html>", null, 0))
        assertTrue(WeatherClient.url(30.0444, 31.2357).startsWith("https://api.open-meteo.com/v1/forecast?latitude=30.0444&longitude=31.2357"))
    }

    @Test fun offline_keeps_last_value_with_its_age() = runTest {
        val clock = MutableClock(t0)
        var online = true
        val cache = MemoryWeatherCache()
        val src = LiveWeatherSource(clock, cache, { LatLon.CAIRO }, { "القاهرة" },
            fetch = { if (online) body else throw IOException("offline") }, scope = TestScope())
        assertTrue(src.refreshNow())
        val first = src.weather.value!!
        assertEquals(cache.load(), first)

        online = false
        clock.now = t0.plusMinutes(45)
        assertTrue(WeatherClient.isStale(first, clock.millis()))
        assertFalse(src.refreshNow())
        assertEquals(first, src.weather.value)
        assertEquals(45, WeatherClient.ageMinutes(src.weather.value!!, clock.millis()))
    }

    @Test fun cached_value_shows_at_start() {
        val cached = WeatherClient.parse(body, "القاهرة", 5L)!!
        val src = LiveWeatherSource(MutableClock(t0), MemoryWeatherCache(cached), { LatLon.CAIRO }, fetch = { error("no") }, scope = TestScope())
        assertEquals(cached, src.weather.value)
        assertFalse(WeatherClient.isStale(src.weather.value, 5L + 29 * 60_000L))
    }
}
