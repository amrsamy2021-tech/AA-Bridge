package dev.caraalink.hub.ui.fuel

import android.content.SharedPreferences
import dev.caraalink.hub.core.FuelFill
import dev.caraalink.hub.core.HubSettings
import dev.caraalink.hub.core.Trip
import dev.caraalink.hub.store.MaintMath
import java.util.Locale
import kotlin.math.roundToInt

/** Petrol grades sold in Egypt that the Hub logs (PLAN 8 #11: 92 and 95 only). */
enum class FuelGrade(val key: String, val defaultPrice: Float) {
    G92("92", 19.25f), G95("95", 21.00f);

    val priceKey: String get() = "hub_fuel_price_$key"

    companion object {
        fun of(key: String?): FuelGrade? = entries.firstOrNull { it.key == key }
    }
}

/**
 * The refuel form's state (PLAN 8 #11), shared by the car sheet and the phone. The amount is in EGP when
 * [byMoney], else in litres; the other unit is worked out from [pricePerL].
 * [id] / [atMs] / [odometerKm] are kept when an existing fill is edited.
 */
data class RefuelDraft(
    val grade: FuelGrade,
    val pricePerL: Float,
    val byMoney: Boolean = true,
    val amount: Float = Refuel.EGP_CHIPS[2],
    val full: Boolean = false,
    val id: Long? = null,
    val atMs: Long? = null,
    val odometerKm: Float? = null,
) {
    val egp: Float get() = if (byMoney) amount else amount * pricePerL
    val liters: Float get() = if (byMoney) amount / pricePerL else amount

    fun step(up: Boolean): RefuelDraft {
        val s = if (byMoney) Refuel.EGP_STEP else Refuel.L_STEP
        return copy(amount = Refuel.clamp(byMoney, amount + if (up) s else -s))
    }

    /** Switch between money and litres keeping the same fill (rounded to the new unit's step). */
    fun mode(money: Boolean): RefuelDraft = if (money == byMoney) this else copy(
        byMoney = money,
        amount = Refuel.clamp(money, if (money) (egp / 5f).roundToInt() * 5f else (liters * 2f).roundToInt() / 2f),
    )

    fun grade(g: FuelGrade, price: Float): RefuelDraft = copy(grade = g, pricePerL = price)

    fun toFill(nowMs: Long, odometer: Float?): FuelFill {
        val at = atMs ?: nowMs
        return FuelFill(id ?: at, at, liters, egp, odometerKm ?: odometer, full)
    }
}

object Refuel {
    const val EGP_STEP = 50f
    const val L_STEP = 1f
    val EGP_CHIPS = listOf(200f, 300f, 500f, 800f)
    val L_CHIPS = listOf(10f, 20f, 30f, 40f)
    const val MIN_EGP = 10f
    const val MAX_EGP = 5000f
    const val MIN_L = 1f
    const val MAX_L = 80f

    /** Grade of the last fill, used as the default choice. */
    const val LAST_GRADE = "hub_fuel_last_grade"
    /** Grade of each saved fill, by fill id (FuelFill has no grade field). */
    private const val GRADE_OF = "hub_fuel_grade_"

    fun clamp(byMoney: Boolean, v: Float): Float =
        if (byMoney) v.coerceIn(MIN_EGP, MAX_EGP) else v.coerceIn(MIN_L, MAX_L)

    fun price(p: SharedPreferences, g: FuelGrade): Float =
        p.getString(g.priceKey, null)?.toFloatOrNull()?.takeIf { it in 1f..100f } ?: g.defaultPrice

    /** Saves a price (steps of 0.25 EGP, 1..100). The price of the grade last used also feeds trip cost. */
    fun setPrice(p: SharedPreferences, g: FuelGrade, egpPerL: Float) {
        val v = FuelStats.clampPrice(egpPerL)
        val e = p.edit().putString(g.priceKey, String.format(Locale.US, "%.2f", v))
        if (lastGrade(p) == g) e.putString(HubSettings.FUEL_PRICE_EGP_PER_L, String.format(Locale.US, "%.2f", v))
        e.apply()
    }

    fun lastGrade(p: SharedPreferences): FuelGrade = FuelGrade.of(p.getString(LAST_GRADE, null)) ?: FuelGrade.G92

    fun gradeOf(p: SharedPreferences, fillId: Long): FuelGrade? = FuelGrade.of(p.getString(GRADE_OF + fillId, null))

    /** Remembers the grade of a saved fill and makes it the default (and the trip-cost price). */
    fun remember(p: SharedPreferences, fillId: Long, g: FuelGrade) {
        p.edit()
            .putString(GRADE_OF + fillId, g.key)
            .putString(LAST_GRADE, g.key)
            .putString(HubSettings.FUEL_PRICE_EGP_PER_L, String.format(Locale.US, "%.2f", price(p, g)))
            .apply()
    }

    /** A fresh form: last grade, its price, 500 EGP. */
    fun newDraft(p: SharedPreferences): RefuelDraft = lastGrade(p).let { RefuelDraft(it, price(p, it)) }

    /** The form for editing [f]: its own price per litre, amount in EGP. */
    fun editDraft(p: SharedPreferences, f: FuelFill): RefuelDraft {
        val g = gradeOf(p, f.id) ?: lastGrade(p)
        val perL = if (f.liters > 0f) f.priceEgp / f.liters else price(p, g)
        return RefuelDraft(g, perL, byMoney = true, amount = f.priceEgp, full = f.full, id = f.id, atMs = f.atMs, odometerKm = f.odometerKm)
    }

    /**
     * Odometer from GPS: the latest fill's reading plus the trips since (WS1's estimate); before any reading,
     * the km of every recorded trip. Consumption only needs the difference between two full fills, so either works.
     */
    fun odometerKm(fills: List<FuelFill>, trips: List<Trip>): Float? =
        MaintMath.odometerKm(fills, trips) ?: trips.takeIf { it.isNotEmpty() }?.sumOf { it.km.toDouble() }?.toFloat()
}
