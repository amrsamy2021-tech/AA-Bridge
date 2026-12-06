package dev.caraalink.hub.voice

import dev.caraalink.hub.core.PrayerName
import java.time.ZonedDateTime
import kotlin.math.roundToInt

/** Egyptian Arabic wording for spoken replies, with Western digits (PLAN §9). Pure. */
object VoicePhrases {

    fun prayer(name: PrayerName): String = when (name) {
        PrayerName.FAJR -> "الفجر"
        PrayerName.SUNRISE -> "الشروق"
        PrayerName.DHUHR -> "الضهر"
        PrayerName.ASR -> "العصر"
        PrayerName.MAGHRIB -> "المغرب"
        PrayerName.ISHA -> "العشا"
    }

    /** "7:05" on a 12-hour clock, as people say it. */
    fun clock(t: ZonedDateTime): String {
        val h = (t.hour % 12).let { if (it == 0) 12 else it }
        return "%d:%02d".format(h, t.minute)
    }

    /** Egyptian counting: دقيقة / دقيقتين / 5 دقايق / 25 دقيقة, ساعة و10 دقايق. */
    fun duration(totalMinutes: Long): String {
        if (totalMinutes < 1) return "أقل من دقيقة"
        val h = totalMinutes / 60
        val m = totalMinutes % 60
        val hours = when (h) {
            0L -> null
            1L -> "ساعة"
            2L -> "ساعتين"
            in 3..10 -> "$h ساعات"
            else -> "$h ساعة"
        }
        val minutes = when (m) {
            0L -> null
            1L -> "دقيقة"
            2L -> "دقيقتين"
            in 3..10 -> "$m دقايق"
            else -> "$m دقيقة"
        }
        return listOfNotNull(hours, minutes).joinToString(" و")
    }

    fun money(egp: Double): String = "${egp.roundToInt()} جنيه"

    fun litres(l: Double): String = when (val r = (l * 2).roundToInt() / 2.0) {
        1.0 -> "لتر"
        2.0 -> "لترين"
        else -> if (r % 1.0 == 0.0) "${r.toInt()} لتر" else "$r لتر"
    }

    const val HELP = "قول مثلاً: روّحني، سجّل بنزين بخمسمية، فين ركنت، الصلاة الجاية، اقرا الرسايل، رد بأنا سايق، رادار هنا."
    const val NO_PERMISSION = "اسمح بالمايك من إعدادات AA Bridge+ على الموبايل."
    const val NOT_HEARD = "مسمعتش حاجة، جرّب تاني."
    const val OFFLINE = "محتاج نت، أو نزّل العربي أوفلاين من إعدادات جوجل على الموبايل."
    const val BUSY = "المايك مشغول دلوقتي، جرّب كمان شوية."
    const val UNAVAILABLE = "التعرّف على الصوت مش متاح على الموبايل ده."
}
