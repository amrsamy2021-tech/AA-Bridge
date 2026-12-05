package dev.caraalink.hub.store

import dev.caraalink.hub.core.FuelFill

/** Consumption from the fill log (U-ST-1). */
object FuelMath {
    /**
     * Litres per 100 km between the first and the last full fill that have an odometer reading:
     * every litre put in after the first full fill, up to and including the last one, over the distance between them.
     * Null until there are two such fills.
     */
    fun litersPer100(fills: List<FuelFill>): Float? {
        val sorted = fills.sortedBy { it.atMs }
        val fulls = sorted.filter { it.full && it.odometerKm != null }
        if (fulls.size < 2) return null
        val first = fulls.first()
        val last = fulls.last()
        val km = last.odometerKm!! - first.odometerKm!!
        if (km <= 0f) return null
        val liters = sorted.filter { it.atMs > first.atMs && it.atMs <= last.atMs }.sumOf { it.liters.toDouble() }
        return (liters / km * 100.0).toFloat()
    }
}
