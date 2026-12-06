package dev.caraalink.hub.wallet

import dev.caraalink.hub.core.Expense
import dev.caraalink.hub.core.ExpenseCategory
import dev.caraalink.hub.core.FuelFill
import dev.caraalink.hub.core.Trip
import java.time.Instant
import java.time.YearMonth
import java.time.ZoneId

/**
 * The car wallet's numbers (FEATURES-v3 F5, U-WL-1). Fuel is read from the fill log and is never an [Expense],
 * so nothing is counted twice.
 */
object WalletMath {

    /** A spend bucket on the wallet: fuel (from the fill log) or one of the expense kinds. */
    enum class Bucket { FUEL, MAINTENANCE, WASH, PARKING, FINES, LICENSE, INSURANCE, TOLLS, OTHER;
        companion object { fun of(c: ExpenseCategory): Bucket = valueOf(c.name) }
    }

    /** One month of the wallet. [byBucket] keeps only buckets that have money, largest first. */
    data class Month(val month: YearMonth, val km: Float, val byBucket: List<Pair<Bucket, Float>>) {
        val total: Float get() = byBucket.sumOf { it.second.toDouble() }.toFloat()
        /** Everything spent over the GPS kilometres, or null under [MIN_KM] where the ratio means nothing. */
        val costPerKm: Float? get() = if (km >= MIN_KM && total > 0f) total / km else null
    }

    /** A line of the "last added" list: a fill or an expense. */
    data class Entry(val atMs: Long, val bucket: Bucket, val amountEgp: Float, val liters: Float? = null, val note: String? = null)

    const val MIN_KM = 20f

    fun month(month: YearMonth, zone: ZoneId, fills: List<FuelFill>, expenses: List<Expense>, trips: List<Trip>): Month {
        fun inMonth(ms: Long) = YearMonth.from(Instant.ofEpochMilli(ms).atZone(zone)) == month
        val sums = LinkedHashMap<Bucket, Double>()
        fills.filter { inMonth(it.atMs) }.forEach { sums.merge(Bucket.FUEL, it.priceEgp.toDouble(), Double::plus) }
        expenses.filter { inMonth(it.atMs) }.forEach { sums.merge(Bucket.of(it.category), it.amountEgp.toDouble(), Double::plus) }
        val km = trips.filter { inMonth(it.startMs) }.sumOf { it.km.toDouble() }.toFloat()
        val buckets = sums.filter { it.value > 0.0 }.map { it.key to it.value.toFloat() }.sortedByDescending { it.second }
        return Month(month, km, buckets)
    }

    /** The newest [limit] fills and expenses, newest first. */
    fun recent(fills: List<FuelFill>, expenses: List<Expense>, limit: Int = 3): List<Entry> =
        (fills.map { Entry(it.atMs, Bucket.FUEL, it.priceEgp, liters = it.liters) } +
            expenses.map { Entry(it.atMs, Bucket.of(it.category), it.amountEgp, note = it.note) })
            .sortedByDescending { it.atMs }
            .take(limit)
}
