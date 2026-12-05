package dev.caraalink.hub.drive

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs

class DriveEngineTest {

    // U-DR-1: city fixture replay: distance within 2 %, max speed exact.
    @Test
    fun cityTripDistanceAndMaxSpeed() {
        val fx = GpsFixture.load("city_trip.csv")
        val engine = DriveEngine()
        engine.startSession(fx.fixes.first().timeMs)
        engine.replay(fx.fixes)
        val km = engine.state.tripKm
        assertTrue("km=$km ref=${fx.refKm}", abs(km - fx.refKm) / fx.refKm < 0.02)
        assertEquals(fx.refMaxKmh, engine.state.tripMaxKmh.toDouble(), 0.01)
    }

    @Test
    fun highwayDistanceWithinTwoPercent() {
        val fx = GpsFixture.load("highway.csv")
        val engine = DriveEngine()
        engine.startSession(fx.fixes.first().timeMs)
        engine.replay(fx.fixes)
        assertTrue(abs(engine.state.tripKm - fx.refKm) / fx.refKm < 0.02)
        assertEquals(fx.refMaxKmh, engine.state.tripMaxKmh.toDouble(), 0.01)
    }

    // U-DR-2: moving after >8 km/h for 3 s, parked after <3 km/h for 20 s, no flapping at a red light.
    @Test
    fun movingParkedHysteresis() {
        val m = MotionDetector()
        m.reset(0)
        m.update(20f, 0); m.update(20f, 1_000); m.update(20f, 2_000)
        assertFalse("not yet 3 s", m.moving)
        m.update(20f, 3_000)
        assertTrue(m.moving)
        for (t in 4..22) m.update(0f, t * 1_000L) // 19 s at a red light
        assertTrue("a red light does not park", m.moving)
        m.update(15f, 23_000)
        for (t in 24..43) m.update(0f, t * 1_000L)
        assertTrue(m.moving)
        m.update(0f, 44_000)
        assertFalse("20 s after stopping at 24 s → parked", m.moving)
        assertEquals(24_000L, m.parkedSinceMs)
        m.update(9f, 47_000); m.update(9f, 48_000)
        assertFalse("brief creep does not start moving", m.moving)
        m.update(2f, 49_000)
        assertFalse(m.moving)
    }

    @Test
    fun cityFixtureNeverFlapsAtRedLights() {
        val fx = GpsFixture.load("city_trip.csv")
        val engine = DriveEngine()
        engine.startSession(fx.fixes.first().timeMs)
        var changes = 0
        var was = false
        engine.replay(fx.fixes) { _, _ -> if (engine.state.moving != was) { changes++; was = engine.state.moving } }
        // Starts moving once; the 12, 18 and 35 s lights: only the 35 s one parks (and moves on again); final stop parks.
        assertEquals(4, changes)
        assertFalse(engine.state.moving)
    }

    // U-DR-3: bad fixes ignored, no spike.
    @Test
    fun badFixesAreIgnored() {
        val fx = GpsFixture.load("city_trip.csv")
        val engine = DriveEngine()
        engine.startSession(fx.fixes.first().timeMs)
        var maxSeen = 0f
        engine.replay(fx.fixes) { _, _ -> maxSeen = maxOf(maxSeen, engine.state.speedKmh) }
        assertTrue("max shown $maxSeen", maxSeen <= fx.refMaxKmh + 0.01)

        val f = SpeedFilter()
        assertNotNull(f.offer(GpsFix(0, 30.0, 31.0, 10f, 5f)))
        assertNull("accuracy 31 m", f.offer(GpsFix(1_000, 30.0001, 31.0, 10f, 31f)))
        assertNull("1 km in 1 s", f.offer(GpsFix(2_000, 30.009, 31.0, 10f, 5f)))
        assertNull("Doppler 250 km/h", f.offer(GpsFix(3_000, 30.0003, 31.0, 69.5f, 5f)))
        assertNotNull(f.offer(GpsFix(4_000, 30.0004, 31.0, 10f, 5f)))
    }

    @Test
    fun filterResyncsWhenTheFirstAnchorWasWrong() {
        val f = SpeedFilter()
        f.offer(GpsFix(0, 31.0, 31.0, 0f, 10f)) // wrong start, 110 km off
        var acceptedAt = -1
        for (i in 1..8) if (f.offer(GpsFix(i * 1_000L, 30.0 + i * 0.00005, 31.0, 5f, 5f)) != null && acceptedAt < 0) acceptedAt = i
        assertEquals(5, acceptedAt)
    }

    // U-DR-4: tunnel, no fix 30 s → hasFix=false, no distance jump on return.
    @Test
    fun tunnelGap() {
        val fx = GpsFixture.load("tunnel.csv")
        val engine = DriveEngine()
        engine.startSession(fx.fixes.first().timeMs)
        var sawNoFix = false
        var stillMovingInTunnel = true
        var prevKm = 0f
        var maxStepKm = 0f
        engine.replay(fx.fixes) { _, _ ->
            if (!engine.state.hasFix) {
                sawNoFix = true
                if (!engine.state.moving) stillMovingInTunnel = false
                assertEquals(0f, engine.state.speedKmh)
                assertFalse(engine.state.overLimit)
            }
            maxStepKm = maxOf(maxStepKm, engine.state.tripKm - prevKm)
            prevKm = engine.state.tripKm
        }
        assertTrue(sawNoFix)
        assertTrue("a tunnel does not park the car", stillMovingInTunnel)
        assertTrue("km=${engine.state.tripKm} ref=${fx.refKm}", abs(engine.state.tripKm - fx.refKm) / fx.refKm < 0.02)
        // 31 s at 60 km/h = 0.52 km: the catch-up step on exit is the drive through the tunnel, nothing more.
        assertTrue("step $maxStepKm", maxStepKm < 0.55f)
    }

    // U-DR-5: cross limit, drop 3 under, cross again → one alert; re-arms only 5 km/h under the limit.
    @Test
    fun speedAlertRearm() {
        val a = SpeedAlert()
        var alerts = 0
        for (s in listOf(80f, 89f, 92f, 95f, 87f, 91f, 93f)) if (a.update(s, 90)) alerts++
        assertEquals(1, alerts)
        assertTrue(a.over)
        a.update(86f, 90); assertFalse(a.over)
        assertFalse("86 is only 4 under", a.update(91f, 90))
        a.update(85f, 90)
        assertTrue("85 re-arms", a.update(91f, 90))
    }

    @Test
    fun engineRaisesOverLimitAndOneAlert() {
        val engine = DriveEngine(limitKmh = { 60 })
        engine.startSession(0)
        var alerts = 0
        var lat = 30.0
        for (i in 0..20) {
            val kmh = if (i < 10) 50f else 70f
            lat += kmh / 3.6 / 111_195.0
            if (engine.onFix(GpsFix(i * 1_000L, lat, 31.0, kmh / 3.6f, 5f)).alert) alerts++
        }
        assertEquals(1, alerts)
        assertTrue(engine.state.overLimit)
    }

    // U-DR-6: 0→105 in the fixture: 0–100 in 9.8 s ±0.2.
    @Test
    fun zeroToHundred() {
        val fx = GpsFixture.load("highway.csv")
        val engine = DriveEngine()
        engine.startSession(fx.fixes.first().timeMs)
        var result: Float? = null
        engine.replay(fx.fixes) { _, e -> e.zeroTo100Sec?.let { result = it } }
        val sec = requireNotNull(result)
        assertEquals(fx.ref.getValue("ref_0_100_s"), sec.toDouble(), 0.2)
        assertEquals(sec, engine.zeroTo100.bestSec)
    }

    @Test
    fun zeroToHundredDropsAbortedRun() {
        val z = ZeroToHundred()
        z.update(0f, 0)
        listOf(30f, 60f, 80f, 70f, 95f, 105f).forEachIndexed { i, s -> assertNull(z.update(s, (i + 1) * 1_000L)) }
    }

    // U-DR-7: link closes → trip saved once with km, time, max, avg, cost = km × L/100 × price.
    @Test
    fun tripSavedOnceOnLinkClose() {
        val fx = GpsFixture.load("city_trip.csv")
        val engine = DriveEngine(litersPer100 = { 8f }, priceEgpPerL = { 17.25f })
        val start = fx.fixes.first().timeMs
        engine.startSession(start)
        engine.replay(fx.fixes)
        val endAt = fx.fixes.last().timeMs + 5_000
        val end = engine.endSession(endAt)
        val trip = requireNotNull(end.trip)
        assertEquals(0L, trip.id)
        assertEquals(start, trip.startMs)
        assertEquals("ends when the car stopped, not at unplug", engine.state.parkedSinceMs, trip.endMs)
        assertEquals(engine.state.tripKm, trip.km, 1e-4f)
        assertEquals(fx.refMaxKmh, trip.maxKmh.toDouble(), 0.01)
        val hours = (trip.endMs - trip.startMs) / 3_600_000f
        assertEquals(trip.km / hours, trip.avgKmh, 0.01f)
        assertEquals(trip.km * 8f / 100f * 17.25f, trip.costEgp!!, 0.01f)
        assertTrue(Geo.decodePolyline(trip.polyline).size > 50)
        assertNull("saved once", engine.endSession(endAt + 1_000).trip)
    }

    @Test
    fun noCostWithoutConsumption() {
        val fx = GpsFixture.load("tunnel.csv")
        val engine = DriveEngine(litersPer100 = { null })
        engine.startSession(fx.fixes.first().timeMs)
        engine.replay(fx.fixes)
        assertNull(engine.endSession(fx.fixes.last().timeMs).trip!!.costEgp)
    }

    @Test
    fun linkUpWithoutDrivingSavesNoTrip() {
        val engine = DriveEngine()
        engine.startSession(0)
        for (i in 0..60) engine.onFix(GpsFix(i * 1_000L, 30.0, 31.0, 0f, 5f))
        assertNull(engine.endSession(61_000).trip)
    }

    @Test
    fun parkedTenMinutesEndsTripAndNextMovementStartsANewOne() {
        val fx = GpsFixture.load("city_trip.csv")
        val engine = DriveEngine()
        engine.startSession(fx.fixes.first().timeMs)
        engine.replay(fx.fixes)
        val parkedAt = requireNotNull(engine.state.parkedSinceMs)
        var finished: dev.caraalink.hub.core.Trip? = null
        var t = fx.fixes.last().timeMs
        while (t < parkedAt + 10 * 60_000 + 2_000) {
            t += 1_000
            engine.tick(t).finishedTrip?.let { assertNull("only once", finished); finished = it }
        }
        assertEquals(parkedAt, requireNotNull(finished).endMs)
        // Move off again: a new trip starts at the movement.
        val last = fx.fixes.last()
        var lat = last.lat
        for (i in 1..10) {
            lat += 0.0001
            engine.onFix(GpsFix(t + i * 1_000L, lat, last.lon, 11f, 5f))
        }
        assertTrue(engine.state.moving)
        assertTrue(engine.state.tripKm < 0.2f)
        assertNull(engine.endSession(t + 20_000).trip) // too short to keep
    }

    // U-ST-3 (engine side): link closes while parked → parking spot is the last good fix.
    @Test
    fun parkingSpotOnLinkClose() {
        val fx = GpsFixture.load("city_trip.csv")
        val engine = DriveEngine()
        engine.startSession(fx.fixes.first().timeMs)
        engine.replay(fx.fixes)
        // A bad fix arrives after parking; it must not become the spot.
        engine.onFix(GpsFix(fx.fixes.last().timeMs + 1_000, 30.2, 31.6, 0f, 60f))
        val spot = requireNotNull(engine.endSession(fx.fixes.last().timeMs + 2_000).parking)
        assertEquals(fx.fixes.last().lat, spot.lat, 1e-9)
        assertEquals(fx.fixes.last().lon, spot.lon, 1e-9)
    }

    @Test
    fun noParkingSpotWhenLinkDropsWhileMoving() {
        val fx = GpsFixture.load("tunnel.csv")
        val engine = DriveEngine()
        engine.startSession(fx.fixes.first().timeMs)
        engine.replay(fx.fixes)
        assertNull(engine.endSession(fx.fixes.last().timeMs).parking)
    }

    @Test
    fun polylineRoundTrip() {
        val pts = listOf(38.5 to -120.2, 40.7 to -120.95, 43.252 to -126.453)
        assertEquals("_p~iF~ps|U_ulLnnqC_mqNvxq`@", Geo.encodePolyline(pts))
        val back = Geo.decodePolyline("_p~iF~ps|U_ulLnnqC_mqNvxq`@")
        back.zip(pts).forEach { (a, b) -> assertEquals(b.first, a.first, 1e-5); assertEquals(b.second, a.second, 1e-5) }
    }
}
