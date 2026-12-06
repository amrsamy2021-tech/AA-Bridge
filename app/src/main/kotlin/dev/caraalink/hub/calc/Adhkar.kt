package dev.caraalink.hub.calc

import dev.caraalink.hub.core.PrayerDay
import dev.caraalink.hub.core.PrayerName
import java.time.DayOfWeek
import java.time.ZonedDateTime

/**
 * Morning and evening adhkar (FEATURES-v3 F2), from Hisn al-Muslim. Quran passages are named, not quoted:
 * the screen asks to recite them, so no verse text can be shown with a typo.
 */
object Adhkar {

    enum class Session { MORNING, EVENING }

    /** One dhikr: its text for each session (they differ in a word or two), how many times, and whether it is a Quran reminder. */
    data class Item(val morning: String, val evening: String, val count: Int, val quran: Boolean = false) {
        fun text(s: Session): String = if (s == Session.MORNING) morning else evening
    }

    private fun same(text: String, count: Int) = Item(text, text, count)

    val ITEMS: List<Item> = listOf(
        Item("آية الكرسي", "آية الكرسي", 1, quran = true),
        Item("سورة الإخلاص والفلق والناس", "سورة الإخلاص والفلق والناس", 3, quran = true),
        Item(
            "أصبحنا وأصبح الملك لله، والحمد لله، لا إله إلا الله وحده لا شريك له، له الملك وله الحمد وهو على كل شيء قدير",
            "أمسينا وأمسى الملك لله، والحمد لله، لا إله إلا الله وحده لا شريك له، له الملك وله الحمد وهو على كل شيء قدير",
            1,
        ),
        Item(
            "اللهم بك أصبحنا، وبك أمسينا، وبك نحيا، وبك نموت، وإليك النشور",
            "اللهم بك أمسينا، وبك أصبحنا، وبك نحيا، وبك نموت، وإليك المصير",
            1,
        ),
        same(
            "اللهم أنت ربي لا إله إلا أنت، خلقتني وأنا عبدك، وأنا على عهدك ووعدك ما استطعت، أعوذ بك من شر ما صنعت، " +
                "أبوء لك بنعمتك علي، وأبوء بذنبي فاغفر لي، فإنه لا يغفر الذنوب إلا أنت",
            1,
        ),
        same("بسم الله الذي لا يضر مع اسمه شيء في الأرض ولا في السماء، وهو السميع العليم", 3),
        same("رضيت بالله ربا، وبالإسلام دينا، وبمحمد صلى الله عليه وسلم نبيا", 3),
        same("اللهم عافني في بدني، اللهم عافني في سمعي، اللهم عافني في بصري، لا إله إلا أنت", 3),
        same("يا حي يا قيوم برحمتك أستغيث، أصلح لي شأني كله، ولا تكلني إلى نفسي طرفة عين", 1),
        same("حسبي الله لا إله إلا هو، عليه توكلت، وهو رب العرش العظيم", 7),
        same("لا إله إلا الله وحده لا شريك له، له الملك وله الحمد، وهو على كل شيء قدير", 10),
        same("اللهم صل وسلم على نبينا محمد", 10),
        same("سبحان الله وبحمده", 100),
    )

    /**
     * Which adhkar fit [now]: morning from Fajr until Dhuhr, evening from Asr until Isha; none otherwise.
     * Without prayer times, nothing is offered (the times are what decide it).
     */
    fun sessionAt(now: ZonedDateTime, day: PrayerDay?): Session? {
        fun at(n: PrayerName) = day?.times?.firstOrNull { it.name == n }?.at
        val fajr = at(PrayerName.FAJR) ?: return null
        val dhuhr = at(PrayerName.DHUHR) ?: return null
        val asr = at(PrayerName.ASR) ?: return null
        val isha = at(PrayerName.ISHA) ?: return null
        return when {
            !now.isBefore(fajr) && now.isBefore(dhuhr) -> Session.MORNING
            !now.isBefore(asr) && now.isBefore(isha) -> Session.EVENING
            else -> null
        }
    }

    /** Surat al-Kahf is read on Friday: from Thursday's Maghrib to Friday's Maghrib (approximated by 18:00 without times). */
    fun isKahfTime(now: ZonedDateTime, day: PrayerDay?): Boolean {
        val maghrib = day?.times?.firstOrNull { it.name == PrayerName.MAGHRIB }?.at
        val afterMaghrib = if (maghrib != null) !now.isBefore(maghrib) else now.hour >= 18
        return when (now.dayOfWeek) {
            DayOfWeek.THURSDAY -> afterMaghrib
            DayOfWeek.FRIDAY -> !afterMaghrib
            else -> false
        }
    }

    /** Progress through one session: which item, how many times said. Pure, so taps are tested on the JVM. */
    data class Progress(val index: Int = 0, val said: Int = 0) {
        val done: Boolean get() = index >= ITEMS.size

        /** One tap: counts the current item, and moves on once its count is reached. */
        fun tap(): Progress {
            if (done) return this
            val next = said + 1
            return if (next >= ITEMS[index].count) Progress(index + 1, 0) else copy(said = next)
        }

        fun skip(): Progress = if (done) this else Progress(index + 1, 0)
        fun previous(): Progress = Progress((index - 1).coerceAtLeast(0), 0)

        /** Share of the whole session done, 0..1, for the progress bar. */
        val fraction: Float get() = (index.toFloat() + if (done) 0f else said.toFloat() / ITEMS[index].count) / ITEMS.size
    }

    /**
     * Saved progress, as one preference string "date|SESSION|index|said". Progress from another day or
     * session reads as a fresh start, so the counter resets by itself every morning and evening.
     */
    fun encode(date: java.time.LocalDate, session: Session, p: Progress): String = "$date|${session.name}|${p.index}|${p.said}"

    fun decode(saved: String?, date: java.time.LocalDate, session: Session): Progress {
        val parts = saved?.split('|') ?: return Progress()
        if (parts.size != 4 || parts[0] != date.toString() || parts[1] != session.name) return Progress()
        val index = parts[2].toIntOrNull()?.coerceIn(0, ITEMS.size) ?: return Progress()
        val said = parts[3].toIntOrNull()?.coerceAtLeast(0) ?: return Progress()
        return Progress(index, if (index < ITEMS.size) said.coerceAtMost(ITEMS[index].count - 1) else 0)
    }
}
