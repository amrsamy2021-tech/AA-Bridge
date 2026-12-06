package dev.caraalink.hub.ui.travel

import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.roundToInt
import kotlin.math.roundToLong

/** Number text for the travel screen: Western digits (PLAN §8), short and stable while driving. */
object TravelFormat {
    private val CLOCK = DateTimeFormatter.ofPattern("h:mm", Locale.US)

    /** Km left: one decimal under 10 km, whole above. */
    fun km(km: Double): String = if (km < 10) String.format(Locale.US, "%.1f", km) else km.roundToInt().toString()

    /** Rough distance for the picker: to 5 km under 100, to 10 km above. */
    fun roundKm(km: Double): String = when {
        km < 100 -> ((km / 5).roundToInt() * 5).coerceAtLeast(5).toString()
        else -> ((km / 10).roundToInt() * 10).toString()
    }

    /** "2:35" from 155 minutes; plain minutes under an hour. */
    fun duration(minutes: Int): String =
        if (minutes < 60) minutes.toString() else String.format(Locale.US, "%d:%02d", minutes / 60, minutes % 60)

    fun whole(v: Double): String = v.roundToInt().toString()

    /** Money to the nearest 5 EGP, with thousands separators. */
    fun grouped(egp: Double): String = String.format(Locale.US, "%,d", ((egp / 5).roundToLong() * 5))

    fun clock(epochMs: Long, zone: ZoneId): String = CLOCK.format(Instant.ofEpochMilli(epochMs).atZone(zone))
}
