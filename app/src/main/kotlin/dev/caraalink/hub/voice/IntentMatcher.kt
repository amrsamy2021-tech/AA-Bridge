package dev.caraalink.hub.voice

import dev.caraalink.hub.core.HubScreen
import dev.caraalink.hub.core.MediaCmd

/**
 * Turns one recognized phrase into a [VoiceCommand] with an ordered rule table (most specific first).
 * Pure Kotlin, no AI: every rule is a set of folded Egyptian keywords and synonyms, so it is fast,
 * offline and fully covered by unit tests (U-VC-1). An AI fallback can later take [VoiceCommand.Unknown].
 */
object IntentMatcher {

    fun match(text: String): VoiceCommand {
        val p = Phrase(text)
        if (p.isEmpty) return VoiceCommand.Unknown("")
        for (rule in RULES) rule(p)?.let { return it }
        return VoiceCommand.Unknown(text.trim())
    }

    // ---- keyword sets (written naturally, folded once) ----

    private val YES = keys("اه", "آه", "أيوه", "ايوا", "أكيد", "تمام", "ماشي", "ابعت", "ابعتها", "ابعته", "نعم", "اوكي", "ok", "okay", "yes", "يلا", "صح")
    private val NO = keys("لا", "لأ", "لاء", "بلاش", "no")
    private val CANCEL = keys("الغي", "إلغاء", "الغاء", "خلاص", "سيبك", "اقفل", "كانسل", "cancel", "انسى", "اسكت")

    private val REPLY = keys("رد", "ردي", "رُد", "قوله", "قولها", "قولهم", "ابعتله", "ابعتلها", "ابعتلهم", "رد_عليه", "قول_له", "ابعت_له", "قول_لها", "ابعت_لها")
    private val REPLY_FILLER = keys("عليه", "عليها", "عليهم", "له", "لها", "لهم", "وقول", "وقوله", "وقولها", "قول", "ب", "بـ", "ان", "إن", "اني", "بان", "بإن", "وقل", "قل", "رساله", "وابعت", "قوله", "قولها", "قولهم")
    private val LOCATION = keys("مكاني", "اللوكيشن", "لوكيشن", "موقعي", "الموقع", "location", "اللوكيشين")

    private val FUEL = keys("بنزين", "بنزينه", "فولت", "فوّلت", "فول", "تفويل", "تموين", "سولار", "بنزينا", "benzine")
    private val LITRE = keys("لتر", "لترات", "ليتر", "ليترات", "لتره", "litre", "liter", "liters")
    private val NEAREST = keys("اقرب", "أقرب", "قريب", "قريبه", "جنبي", "حواليا")
    private val PLACE_KINDS = keys("بنزينه", "محطه", "بنزين", "جامع", "مسجد", "كافيه", "قهوه", "صيدليه", "مستشفى", "مستشفي", "مطعم", "سوبرماركت", "ماركت", "atm", "بنك", "ركنه", "جراج", "باركنج", "حمام", "استراحه")

    private val RADAR = keys("رادار", "ردار", "الرادار", "كاميرا", "كاميره", "radar")
    private val BUMP = keys("مطب", "مطبات", "المطب", "حفره", "حفر", "مطبين")
    private val PARK = keys("ركنت", "ركنا", "ركنتها", "راكن", "ركنه", "ركنتها")
    private val CAR = keys("العربيه", "عربيتي", "العربيه")
    private val WHERE = keys("فين", "وين", "مكان", "مكانها")

    private val PRAYER = keys("الصلاه", "صلاه", "الاذان", "اذان", "الأذان", "الضهر", "الظهر", "العصر", "المغرب", "العشا", "العشاء", "الفجر")
    private val READ = keys("اقرا", "اقرالي", "اقراها", "اقراهم", "اقرأ", "اقرأها", "قرالي", "read")
    private val MESSAGES = keys("الرسايل", "رسايل", "الرساله", "رساله", "رسائل", "مسج", "مسجات", "الماسدجات", "ماسدج", "واتساب", "الواتس", "واتس", "الواتساب", "whatsapp", "messages")
    private val MSG_QUESTION = keys("مين", "جالي", "جديد", "جديده", "في", "فيه", "عندي")
    private val SILENCE = keys("اسكت", "سكت", "اسكتلي", "كتم", "اكتم", "ميوت", "mute", "متقراش", "وقف", "بطل")
    private val ALL = keys("الكل", "كله", "كلها", "خالص")

    private val THEME = keys("ثيم", "الثيم", "الوضع", "وضع", "شكل", "الشكل", "مود", "theme", "الالوان", "الشاشه")
    private val NIGHT = keys("ليلي", "الليلي", "ليل", "الليل", "غامق", "dark", "داكن")
    private val DAY = keys("نهاري", "النهاري", "نهار", "النهار", "فاتح", "light")

    private val ADHKAR = keys("الاذكار", "اذكار", "أذكار", "الأذكار", "ذكر", "الذكر", "تسبيح", "اذكاري")
    private val MEDIA_NOUN = keys("المزيكا", "مزيكا", "الاغنيه", "اغنيه", "الاغاني", "اغاني", "الموسيقى", "موسيقى", "الصوت", "الاغنيه", "music", "سبوتيفاي", "spotify", "الراديو")
    private val NEXT = keys("اللي_بعده", "اللي_بعدها", "التاليه", "التالي", "بعدها", "بعده", "next", "الجايه", "غير", "غيرها", "غيّر")
    private val PREV = keys("اللي_قبله", "اللي_قبلها", "السابقه", "قبلها", "قبله", "previous", "ارجع")
    private val PAUSE = keys("وقف", "اوقف", "وقّف", "pause", "استوب", "stop", "بطل")
    private val PLAY = keys("شغل", "شغّل", "كمل", "play", "شغلي", "شغلّي")

    private val TIME = keys("الساعه_كام", "كام_الساعه", "الوقت", "الساعه")
    private val SPEED = keys("سرعتي", "السرعه", "ماشي_كام", "بسرعه_كام")
    private val SPEEDO = keys("العداد", "عداد", "سبيدو", "السبيدو")
    private val TRIPS = keys("الرحلات", "رحلاتي", "المشاوير", "مشاويري", "رحلات")
    private val MAINT = keys("الصيانه", "صيانه", "الزيت", "زيت", "الكاوتش", "الصيانات")
    private val HOME_SCREEN = keys("الرئيسيه", "الهوم", "home", "الشاشه_الرئيسيه", "البدايه")
    private val VIDEO = keys("فيديو", "الفيديو", "يوتيوب", "اليوتيوب", "youtube")
    private val AA = keys("اندرويد", "أندرويد", "اوتو", "الخرايط", "الخريطه", "خرايط", "جوجل_ماب", "ماب", "maps", "android")
    private val OPEN = keys("افتح", "افتحلي", "وريني", "ورّيني", "اعرض", "روح", "خش", "ادخل", "open", "هات")

    private val GUEST = keys("الضيوف", "ضيوف", "ضيف", "الضيف", "guest")
    private val CALL = keys("اتصل", "كلم", "رن", "call", "اتصلي", "كلملي")
    private val HELP = keys("ساعدني", "مساعده", "الاوامر", "اوامر", "help", "بتعمل_ايه", "تقدر_تعمل", "تعرف_تعمل")

    private val HOME_PLACE = keys("البيت", "بيت", "عالبيت", "بيتي", "المنزل", "home", "للبيت")
    private val WORK_PLACE = keys("الشغل", "شغل", "شغلي", "عالشغل", "المكتب", "للشغل", "الشركه", "work")
    private val GO_HOME_VERBS = keys("روحني", "روّحني", "روحنا", "روحيني", "رجعني", "روح")
    private val GO = keys("وديني", "ودّيني", "ودينا", "خدني", "خدنا", "روحني", "روح", "اروح", "نروح", "رايح", "رايحين", "عايز_اروح", "اطلع", "اطلع_على", "دلني", "navigate", "go", "امشي", "على", "علي", "سوق")

    // ---- rules, most specific first ----

    private val RULES: List<(Phrase) -> VoiceCommand?> = listOf(
        // Short answers to a pending question ("ابعت؟").
        { p -> if (p.size <= 2 && p.has(YES) && !p.has(MESSAGES) && !p.has(REPLY)) VoiceCommand.Yes else null },
        { p -> if (p.size <= 2 && p.has(NO)) VoiceCommand.No else null },
        // "اسكت الكل" silences messages; a bare "اسكت" / "خلاص" just stops the assistant.
        { p -> if (p.has(SILENCE) && (p.has(MESSAGES) || p.has(ALL))) VoiceCommand.SilenceMessages else null },
        { p -> if (p.size <= 2 && p.has(CANCEL) && !p.has(MEDIA_NOUN)) VoiceCommand.Cancel else null },
        // Messages: reply, read.
        { p -> replyOf(p) },
        { p -> if (p.has(READ) || (p.has(MESSAGES) && (p.has(MSG_QUESTION) || p.size <= 2))) VoiceCommand.ReadMessages else null },
        // Road marks before anything with "هنا".
        { p -> if (p.has(RADAR)) VoiceCommand.MarkRadar else null },
        { p -> if (p.has(BUMP)) VoiceCommand.MarkBump else null },
        // "أقرب بنزينة" is a search, "سجل بنزين بـ500" is a fill.
        { p -> nearbyOf(p) },
        { p -> fuelOf(p) },
        { p -> if (p.has(PARK) || (p.has(CAR) && p.has(WHERE))) VoiceCommand.WhereParked else null },
        { p -> if (p.has(ADHKAR)) VoiceCommand.Adhkar else null },
        { p -> if (p.has(PRAYER)) VoiceCommand.NextPrayer else null },
        { p -> themeOf(p) },
        { p -> if (p.has(GUEST)) VoiceCommand.GuestOn else null },
        { p -> if (p.has(CALL)) VoiceCommand.Call else null },
        { p -> if (p.has(HELP)) VoiceCommand.Help else null },
        { p -> if (p.has(SPEED) && !p.has(SPEEDO)) VoiceCommand.MySpeed else null },
        { p -> if (p.has(TIME) && !p.has(PRAYER)) VoiceCommand.WhatTime else null },
        { p -> mediaOf(p) },
        { p -> placeOf(p) },
        { p -> screenOf(p) },
    )

    private fun replyOf(p: Phrase): VoiceCommand? {
        val at = p.indexOf(REPLY)
        if (at < 0) return null
        val restFrom = p.skipping(at + p.lengthAt(at, REPLY), REPLY_FILLER)
        val rest = p.originalFrom(restFrom)
        val restFolded = p.wordsFrom(restFrom)
        if (restFolded.any { it in LOCATION.single } || p.has(LOCATION)) return VoiceCommand.Reply(null, location = true)
        // Recognizers often glue "ب" to the reply: "رد بانا سايق".
        val text = rest.let { if (it.startsWith("بأ") || it.startsWith("بإ") || it.startsWith("با")) it.substring(1) else it }.trim()
        return VoiceCommand.Reply(text.ifEmpty { null })
    }

    private fun nearbyOf(p: Phrase): VoiceCommand? {
        if (!p.has(NEAREST)) return null
        val kind = p.indexOf(PLACE_KINDS)
        return if (kind >= 0) VoiceCommand.Navigate(p.original[kind], nearby = true) else null
    }

    private fun fuelOf(p: Phrase): VoiceCommand? {
        if (!p.has(FUEL)) return null
        val n = EgyptianNumbers.first(p.words)
        if (n == null || n.value <= 0) return VoiceCommand.LogFuel(null, null)
        val litres = p.words.drop(n.until).take(2).any { it in LITRE.single || ArabicText.stem(it) in LITRE.single }
        return if (litres) VoiceCommand.LogFuel(null, n.value) else VoiceCommand.LogFuel(n.value, null)
    }

    private fun themeOf(p: Phrase): VoiceCommand? {
        val night = p.has(NIGHT)
        val day = p.has(DAY)
        if (!night && !day) return null
        if (!p.has(THEME) && p.size > 2) return null
        return VoiceCommand.Theme(night = night)
    }

    private fun mediaOf(p: Phrase): VoiceCommand? {
        val noun = p.has(MEDIA_NOUN)
        return when {
            p.has(NEXT) && (noun || p.size <= 3) -> VoiceCommand.Media(MediaCmd.NEXT)
            p.has(PREV) && (noun || p.size <= 3) -> VoiceCommand.Media(MediaCmd.PREVIOUS)
            p.has(PAUSE) && (noun || p.size <= 2) -> VoiceCommand.Media(MediaCmd.PLAY_PAUSE)
            p.has(PLAY) && noun -> VoiceCommand.Media(MediaCmd.PLAY_PAUSE)
            else -> null
        }
    }

    private fun placeOf(p: Phrase): VoiceCommand? {
        if (p.has(HOME_PLACE) || (p.size <= 2 && p.words.any { it in GO_HOME_VERBS.single && it != "روح" })) {
            return if (p.has(WORK_PLACE) && !p.has(HOME_PLACE)) VoiceCommand.GoWork else VoiceCommand.GoHome
        }
        if (p.has(WORK_PLACE) && (p.has(GO) || p.size <= 2)) return VoiceCommand.GoWork
        val go = p.indexOf(GO)
        if (go < 0) return null
        val from = p.skipping(go + p.lengthAt(go, GO), GO)
        val query = p.originalFrom(from).trim()
        return if (query.isEmpty() || query.length < 2) null else VoiceCommand.Navigate(query)
    }

    private fun screenOf(p: Phrase): VoiceCommand? {
        val screen = when {
            p.has(SPEEDO) -> HubScreen.SPEEDO
            p.has(TRIPS) -> HubScreen.TRIPS
            p.has(MAINT) -> HubScreen.MAINT
            p.has(VIDEO) -> HubScreen.VIDEO
            p.has(HOME_SCREEN) -> HubScreen.HOME
            p.has(AA) -> return VoiceCommand.OpenAndroidAuto
            else -> return null
        }
        return VoiceCommand.Open(screen)
    }

    /** One keyword set: single words, and multi-word keys written with "_" ("اللي_بعده"). */
    internal class Keys(val single: Set<String>, val multi: List<List<String>>)

    private fun keys(vararg raw: String): Keys {
        val single = HashSet<String>()
        val multi = ArrayList<List<String>>()
        for (r in raw) {
            val parts = r.split('_').map(ArabicText::fold).filter { it.isNotEmpty() }
            if (parts.size == 1) single += parts[0] else multi += parts
        }
        return Keys(single, multi)
    }

    /** The phrase as folded words, kept index-aligned with the words as heard (for reply text and place names). */
    internal class Phrase(raw: String) {
        val original: List<String>
        val words: List<String>

        init {
            val o = ArrayList<String>()
            val w = ArrayList<String>()
            for (token in raw.trim().split(Regex("\\s+"))) {
                val f = ArabicText.fold(token)
                val heard = token.replace(EDGE_PUNCT, "")
                if (f.isEmpty()) continue
                // fold() may split a token ("رد،قوله"): keep each piece aligned with itself.
                val pieces = f.split(' ')
                if (pieces.size == 1) { o += heard; w += f } else pieces.forEach { o += it; w += it }
            }
            original = o
            words = w
        }

        val size: Int get() = words.size
        val isEmpty: Boolean get() = words.isEmpty()

        fun has(k: Keys): Boolean = indexOf(k) >= 0

        fun indexOf(k: Keys): Int {
            for (i in words.indices) if (lengthAt(i, k) > 0) return i
            return -1
        }

        /** How many words of a key in [k] start at [i]; 0 when none does. Longest key wins. */
        fun lengthAt(i: Int, k: Keys): Int {
            var best = 0
            for (m in k.multi) {
                if (i + m.size <= words.size && m.indices.all { j -> same(words[i + j], m[j]) }) best = maxOf(best, m.size)
            }
            if (best == 0 && (words[i] in k.single || ArabicText.stem(words[i]) in k.single)) best = 1
            return best
        }

        /** First index from [from] whose word is not in [filler]. */
        fun skipping(from: Int, filler: Keys): Int {
            var i = from
            while (i < words.size) {
                val n = lengthAt(i, filler)
                if (n == 0) break
                i += n
            }
            return i
        }

        fun originalFrom(i: Int): String = original.drop(i).joinToString(" ")
        fun wordsFrom(i: Int): List<String> = words.drop(i)

        private fun same(word: String, key: String) = word == key || ArabicText.stem(word) == key

        private companion object {
            val EDGE_PUNCT = Regex("""^[\p{P}\p{S}]+|[\p{P}\p{S}]+$""")
        }
    }
}
