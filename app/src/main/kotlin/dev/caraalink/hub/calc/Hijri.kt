package dev.caraalink.hub.calc

import java.time.LocalDate
import java.time.chrono.HijrahDate
import java.time.temporal.ChronoField
import java.util.Locale

/** Hijri date from java.time's Umm al-Qura calendar, shifted by the user's `hijri_offset_days` (-2..2). */
object Hijri {

    data class Date(val day: Int, val month: Int, val year: Int)

    private val AR = listOf(
        "محرم", "صفر", "ربيع الأول", "ربيع الآخر", "جمادى الأولى", "جمادى الآخرة",
        "رجب", "شعبان", "رمضان", "شوال", "ذو القعدة", "ذو الحجة",
    )
    private val EN = listOf(
        "Muharram", "Safar", "Rabi I", "Rabi II", "Jumada I", "Jumada II",
        "Rajab", "Shaban", "Ramadan", "Shawwal", "Dhu al-Qadah", "Dhu al-Hijjah",
    )

    fun of(date: LocalDate, offsetDays: Int = 0): Date {
        val h = HijrahDate.from(date.plusDays(offsetDays.toLong()))
        return Date(h.get(ChronoField.DAY_OF_MONTH), h.get(ChronoField.MONTH_OF_YEAR), h.get(ChronoField.YEAR))
    }

    fun monthName(month: Int, locale: Locale): String =
        (if (locale.language == "ar") AR else EN)[month - 1]

    /** "25 جمادى الآخرة 1448" or "25 Jumada II 1448" (ASCII digits; screens localise them). */
    fun format(date: LocalDate, offsetDays: Int = 0, locale: Locale = Locale("ar")): String {
        val h = of(date, offsetDays)
        return "${h.day} ${monthName(h.month, locale)} ${h.year}"
    }
}
