package dev.caraalink.hub.ui.fuel

import dev.caraalink.hub.core.FuelFill
import java.time.Instant
import java.time.YearMonth
import java.time.ZoneId

/** Plain calculations behind the fuel screen, kept out of Compose so they are unit-tested. */
object FuelStats {
    /** EGP spent per calendar month, oldest first, for the [months] months ending with the one [now] is in. */
    fun monthlySpend(fills: List<FuelFill>, now: YearMonth, zone: ZoneId, months: Int = 6): List<Pair<YearMonth, Float>> {
        val byMonth = fills.groupBy { YearMonth.from(Instant.ofEpochMilli(it.atMs).atZone(zone)) }
            .mapValues { (_, list) -> list.sumOf { it.priceEgp.toDouble() }.toFloat() }
        return (months - 1 downTo 0).map { back -> now.minusMonths(back.toLong()).let { it to (byMonth[it] ?: 0f) } }
    }

    fun lastFill(fills: List<FuelFill>): FuelFill? = fills.maxByOrNull { it.atMs }

    /** Best guess of the odometer: the highest reading typed at a fill. */
    fun odometerKm(fills: List<FuelFill>): Float? = fills.mapNotNull { it.odometerKm }.maxOrNull()

    /** Litres on the quick-add card: whole litres, 1 to 80. */
    fun clampLiters(l: Float): Float = l.coerceIn(1f, 80f)

    /** Price per litre on the quick-add card: steps of 0.25 EGP, 1 to 100. */
    fun clampPrice(p: Float): Float = (Math.round(p * 4f) / 4f).coerceIn(1f, 100f)

    /** Average spend of the months that had any, leaving out the month in progress (last entry) when others exist. */
    fun average(months: List<Pair<YearMonth, Float>>): Float? {
        val done = months.dropLast(1).map { it.second }.filter { it > 0f }
        val use = done.ifEmpty { months.map { it.second }.filter { it > 0f } }
        return if (use.isEmpty()) null else use.average().toFloat()
    }
}
