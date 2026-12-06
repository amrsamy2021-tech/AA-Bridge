package dev.caraalink.hub.travel

import android.content.SharedPreferences
import dev.caraalink.hub.core.HubSettings
import java.util.Locale

/**
 * Travel mode settings and memory, in the app's default SharedPreferences. The auto-start distance is the
 * shared WS0b key [HubSettings.TRAVEL_AUTO_KM]; the rest are travel's own.
 */
class TravelPrefs(private val p: SharedPreferences) {

    fun config(): TravelConfig = TravelConfig(
        autoStart = p.getBoolean(AUTO_ON, DEFAULTS.autoStart),
        autoKm = HubSettings.read(p).travelAutoKm,
        fallbackLitersPer100 = p.getString(L100, null)?.toFloatOrNull()?.takeIf { it in MIN_L100..MAX_L100 } ?: DEFAULTS.fallbackLitersPer100,
        tankLiters = p.getInt(TANK_L, DEFAULTS.tankLiters.toInt()).coerceIn(MIN_TANK, MAX_TANK).toFloat(),
        reservePercent = p.getInt(RESERVE_PCT, DEFAULTS.reservePercent).coerceIn(MIN_RESERVE, MAX_RESERVE),
        autoDua = p.getBoolean(AUTO_DUA, DEFAULTS.autoDua),
    )

    fun setAutoStart(on: Boolean) = p.edit().putBoolean(AUTO_ON, on).apply()
    fun setAutoKm(km: Int) = p.edit().putInt(HubSettings.TRAVEL_AUTO_KM, km.coerceIn(MIN_AUTO_KM, MAX_AUTO_KM)).apply()
    fun setFallbackL100(v: Float) =
        p.edit().putString(L100, String.format(Locale.US, "%.1f", v.coerceIn(MIN_L100, MAX_L100))).apply()
    fun setTank(l: Int) = p.edit().putInt(TANK_L, l.coerceIn(MIN_TANK, MAX_TANK)).apply()
    fun setReserve(pct: Int) = p.edit().putInt(RESERVE_PCT, pct.coerceIn(MIN_RESERVE, MAX_RESERVE)).apply()
    fun setAutoDua(on: Boolean) = p.edit().putBoolean(AUTO_DUA, on).apply()

    /** Recent destinations, newest first. */
    fun recent(): List<Place> = TravelPlaces.decode(p.getString(RECENT, null))
    fun remember(place: Place) = p.edit().putString(RECENT, TravelPlaces.encode(TravelPlaces.pushRecent(recent(), place))).apply()

    /** The trip in progress, kept so a reconnect (or an app restart) picks it up again. */
    fun active(nowMs: Long): Place? {
        val at = p.getLong(ACTIVE_AT, 0)
        if (nowMs - at > RESUME_WITHIN_MS) return null
        return TravelPlaces.decode(p.getString(ACTIVE, null)).firstOrNull()
    }
    fun setActive(place: Place?, nowMs: Long) {
        val e = p.edit()
        if (place == null) e.remove(ACTIVE).remove(ACTIVE_AT) else e.putString(ACTIVE, TravelPlaces.encode(listOf(place))).putLong(ACTIVE_AT, nowMs)
        e.apply()
    }

    companion object {
        private val DEFAULTS = TravelConfig()
        const val AUTO_ON = "hub_travel_auto_on"
        const val L100 = "hub_travel_l100"
        const val TANK_L = "hub_travel_tank_l"
        const val RESERVE_PCT = "hub_travel_reserve_pct"
        const val AUTO_DUA = "hub_travel_auto_dua"
        const val RECENT = "hub_travel_recent"
        const val ACTIVE = "hub_travel_active"
        const val ACTIVE_AT = "hub_travel_active_at"

        const val MIN_AUTO_KM = 30; const val MAX_AUTO_KM = 400
        const val MIN_L100 = 4f; const val MAX_L100 = 20f
        const val MIN_TANK = 30; const val MAX_TANK = 90
        const val MIN_RESERVE = 10; const val MAX_RESERVE = 40
        /** A trip left running is resumed on reconnect within this time (a stop for lunch, a phone restart). */
        const val RESUME_WITHIN_MS = 12 * 3_600_000L
    }
}
