package dev.caraalink.hub.store

import dev.caraalink.hub.core.FuelFill
import dev.caraalink.hub.core.MaintItem
import dev.caraalink.hub.core.Trip
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class StoreMathTest {
    private val day = 86_400_000L

    // U-ST-1: two full fills 450 km apart, 36 L → 8.0 L/100 km.
    @Test
    fun litersPer100BetweenFullFills() {
        val fills = listOf(
            FuelFill(1, 1 * day, 40f, 560f, 10_000f, full = true),
            FuelFill(2, 5 * day, 36f, 504f, 10_450f, full = true),
        )
        assertEquals(8.0f, FuelMath.litersPer100(fills)!!, 0.001f)
    }

    @Test
    fun partialFillsCountTowardsTheNextFullOne() {
        val fills = listOf(
            FuelFill(1, 1 * day, 40f, 0f, 10_000f, full = true),
            FuelFill(2, 3 * day, 20f, 0f, null, full = false),
            FuelFill(3, 6 * day, 28f, 0f, 10_600f, full = true),
        )
        assertEquals(8.0f, FuelMath.litersPer100(fills)!!, 0.001f)
    }

    @Test
    fun noConsumptionUntilTwoFullFills() {
        assertNull(FuelMath.litersPer100(emptyList()))
        assertNull(FuelMath.litersPer100(listOf(FuelFill(1, day, 40f, 0f, 10_000f, true), FuelFill(2, 2 * day, 10f, 0f, 10_100f, false))))
    }

    // U-ST-2: oil every 5000 km, last at 12 000, now 16 200 → 800 km left, warn under 1000.
    @Test
    fun maintenanceKmLeftAndLevel() {
        val oil = MaintItem(1, "oil", everyKm = 5_000, everyDays = null, lastKm = 12_000f, lastAtMs = 0)
        val s = MaintMath.status(oil, nowKm = 16_200f, nowMs = 10 * day)
        assertEquals(800f, s.kmLeft!!, 0.001f)
        assertEquals(MaintMath.Level.WARN, s.level)
        assertEquals(MaintMath.Level.OK, MaintMath.status(oil, 15_900f, 10 * day).level)
        assertEquals(MaintMath.Level.DUE, MaintMath.status(oil, 17_100f, 10 * day).level)
    }

    @Test
    fun maintenanceByDate() {
        val licence = MaintItem(3, "licence", everyKm = null, everyDays = 365, lastKm = null, lastAtMs = 0)
        assertEquals(43, MaintMath.status(licence, null, 322 * day).daysLeft)
        assertEquals(MaintMath.Level.OK, MaintMath.status(licence, null, 322 * day).level)
        assertEquals(MaintMath.Level.WARN, MaintMath.status(licence, null, 360 * day).level)
        assertEquals(MaintMath.Level.DUE, MaintMath.status(licence, null, 366 * day).level)
    }

    @Test
    fun odometerFromLastReadingPlusLaterTrips() {
        val fills = listOf(FuelFill(1, 10 * day, 30f, 0f, 16_000f, true), FuelFill(2, 20 * day, 5f, 0f, null, false))
        val trips = listOf(
            Trip(1, 9 * day, 9 * day + 1, 50f, 0f, 0f, null, null, null, ""),
            Trip(2, 11 * day, 11 * day + 1, 120f, 0f, 0f, null, null, null, ""),
            Trip(3, 12 * day, 12 * day + 1, 80f, 0f, 0f, null, null, null, ""),
        )
        assertEquals(16_200f, MaintMath.odometerKm(fills, trips)!!, 0.01f)
        assertNull(MaintMath.odometerKm(emptyList(), trips))
    }
}
