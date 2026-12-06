package dev.caraalink.hub.audio.eq

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class EqMathTest {
    private val eps = 1e-4f

    @Test fun presetsMatchThePrototype() {
        assertEquals(8, EqPreset.entries.size)
        EqPreset.entries.forEach { assertEquals(it.key, EqBands.COUNT, it.gains.size) }
        assertEquals(listOf(4, 3, 1, 0, -1, 0, 1, 2, 3, 2), EqPreset.DEFAULT.gains)
        assertEquals(EqPreset.QURAN, EqPreset.of("quran"))
        assertNull(EqPreset.of("custom"))
    }

    @Test fun bandLabelsAndCutoffs() {
        assertEquals(listOf("31", "62", "125", "250", "500", "1k", "2k", "4k", "8k", "16k"), List(10) { EqBands.label(it) })
        val cut = List(10) { EqBands.cutoffHz(it) }
        assertTrue(cut.zipWithNext().all { (a, b) -> a < b })
        assertEquals(20_000f, cut.last(), eps)
    }

    @Test fun settingsNormalizeAndEdit() {
        val bad = EqSettings(preset = "nope", bands = listOf(99, -99), bass = 400, balance = -500).normalized()
        assertEquals(EqSettings.CUSTOM, bad.preset)
        assertEquals(listOf(12, -12) + List(8) { 0 }, bad.bands)
        assertEquals(100, bad.bass)
        assertEquals(-100, bad.balance)

        val dragged = EqSettings().withBand(3, 20)
        assertEquals(EqSettings.CUSTOM, dragged.preset)
        assertEquals(12, dragged.bands[3])
        assertEquals(EqPreset.ROCK.gains, dragged.withPreset(EqPreset.ROCK).bands)
    }

    @Test fun bandsCsvRoundTrip() {
        val b = EqPreset.NIGHT.gains
        assertEquals(b, EqSettings.bandsFromCsv(EqSettings.bandsToCsv(b)))
        assertNull(EqSettings.bandsFromCsv("1,2,3"))
        assertNull(EqSettings.bandsFromCsv("a,b,c,d,e,f,g,h,i,j"))
        assertNull(EqSettings.bandsFromCsv(null))
        assertEquals(List(10) { 12 }, EqSettings.bandsFromCsv(List(10) { "30" }.joinToString(",")))
    }

    @Test fun speedVolumeFollowsTheBars() {
        // Prototype bars: 40 → +0, 60 → +1, 80 → +2, 100 → +3, 120 → +4, 140 → +5.
        mapOf(0f to 0f, 39f to 0f, 59f to 0f, 60f to 1f, 79f to 1f, 80f to 2f, 100f to 3f, 120f to 4f, 140f to 5f, 200f to 5f)
            .forEach { (kmh, db) -> assertEquals("$kmh km/h", db, EqMath.speedBoostDb(kmh), eps) }
    }

    @Test fun balanceCutsTheOtherSide() {
        assertEquals(0f to 0f, EqMath.balanceDb(0))
        val (l, r) = EqMath.balanceDb(50) // toward the right: left is cut ~6 dB
        assertEquals(-6.02f, l, 0.01f)
        assertEquals(0f, r, eps)
        assertEquals(EqMath.BALANCE_FLOOR_DB, EqMath.balanceDb(-100).second, eps)
    }

    @Test fun planIsFlatWhenOff() {
        assertEquals(EqPlan.OFF, EqMath.plan(EqSettings(on = false), speedDb = 4f))
    }

    @Test fun planAddsBassLoudnessSpeedAndHeadroom() {
        val s = EqSettings(preset = "flat", bands = EqPreset.FLAT.gains, bass = 100, loudness = 0, surround = 40, balance = 0)
        val p = EqMath.plan(s, speedDb = 3f)
        assertTrue(p.enabled)
        assertEquals(EqMath.BASS_MAX_DB, p.leftDb[0], eps)
        assertEquals(0f, p.leftDb[5], eps)
        assertEquals(p.leftDb, p.rightDb)
        // Input gain = speed boost minus half the biggest boost.
        assertEquals(3f - EqMath.BASS_MAX_DB / 2, p.inputGainDb, eps)
        assertEquals(400, p.surroundStrength)

        val noSpeed = EqMath.plan(s.copy(speedVolume = false), speedDb = 3f)
        assertEquals(-EqMath.BASS_MAX_DB / 2, noSpeed.inputGainDb, eps)
    }

    @Test fun defaultPlanStaysWithinSaneLimits() {
        val p = EqMath.plan(EqSettings(), speedDb = 5f)
        assertTrue(p.leftDb.all { it in -12f..(12f + EqMath.BASS_MAX_DB + EqMath.LOUD_MAX_DB) })
        assertTrue(p.inputGainDb <= 5f)
    }

    @Test fun speedGlideIsGentle() {
        val g = SpeedBoostGlide(dbPerSecond = 1f)
        assertEquals(0.5f, g.next(3f, 500), eps)
        assertEquals(1.5f, g.next(3f, 1_000), eps)
        assertEquals(3f, g.next(3f, 10_000), eps) // long gaps are capped at 5 s, still reaches 3
        assertEquals(2f, g.next(0f, 1_000), eps)
    }

    @Test fun targetsPreferAaThenGlobalThenPlayers() {
        assertEquals(setOf(77), EqTargets.choose(aaTrack = 77, globalAllowed = true, playerSessions = setOf(5)))
        assertEquals(setOf(EqTargets.GLOBAL), EqTargets.choose(null, true, setOf(5)))
        assertEquals(setOf(5, 6), EqTargets.choose(null, false, setOf(5, 6)))
        assertFalse(EqTargets.choose(null, false, emptySet()).isNotEmpty())
    }
}
