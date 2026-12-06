package dev.caraalink.hub.voice

import dev.caraalink.hub.core.HubScreen
import dev.caraalink.hub.core.MediaCmd
import dev.caraalink.hub.voice.VoiceCommand.*
import org.junit.Assert.assertEquals
import org.junit.Test

/** U-VC-1: Egyptian phrasings, with diacritics, hamza and ta-marbuta variants and recognizer quirks. */
class IntentMatcherTest {

    private val cases: List<Pair<String, VoiceCommand>> = listOf(
        // Navigation
        "روّحني" to GoHome,
        "روحني" to GoHome,
        "روحنا البيت" to GoHome,
        "وديني البيت" to GoHome,
        "عايز أروح البيت" to GoHome,
        "رجّعني على البيت" to GoHome,
        "وديني الشغل" to GoWork,
        "خدني على الشغل" to GoWork,
        "رايحين المكتب" to GoWork,
        "وديني مدينة نصر" to Navigate("مدينة نصر"),
        "خدني على سيتي ستارز" to Navigate("سيتي ستارز"),
        "فين أقرب بنزينة؟" to Navigate("بنزينة", nearby = true),
        "أقرب جامع" to Navigate("جامع", nearby = true),
        "عايز أقرب صيدلية" to Navigate("صيدلية", nearby = true),
        // Fuel
        "سجّل بنزين بـ500" to LogFuel(500.0, null),
        "سجل بنزين ب 500" to LogFuel(500.0, null),
        "سجل بنزين بخمسميه" to LogFuel(500.0, null),
        "فوّلت بتلتميه وخمسين" to LogFuel(350.0, null),
        "سجل بنزين ٣٠٠ جنيه" to LogFuel(300.0, null),
        "حطيت بنزين عشرين لتر" to LogFuel(null, 20.0),
        "سجل بنزين ٢٥ لتر" to LogFuel(null, 25.0),
        "سجل بنزين" to LogFuel(null, null),
        "بنزين بألف" to LogFuel(1000.0, null),
        // Parking
        "فين ركنت؟" to WhereParked,
        "انا راكن فين" to WhereParked,
        "العربية فين" to WhereParked,
        // Prayer
        "الصلاة الجاية امتى؟" to NextPrayer,
        "العصر الساعة كام" to NextPrayer,
        "فاضل قد ايه على الأذان" to NextPrayer,
        "المغرب إمتى" to NextPrayer,
        // Messages
        "اقرا الرسايل" to ReadMessages,
        "اقرألي الرسائل" to ReadMessages,
        "مين بعتلي على الواتس؟" to ReadMessages,
        "في رسايل جديدة؟" to ReadMessages,
        "الرسايل" to ReadMessages,
        "رد بأنا سايق" to Reply("أنا سايق"),
        "رد عليه قوله هوصل كمان عشر دقايق" to Reply("هوصل كمان عشر دقايق"),
        "ابعتله تمام" to Reply("تمام"),
        "ابعتله مكاني" to Reply(null, location = true),
        "رد ابعت اللوكيشن" to Reply(null, location = true),
        "اسكت الكل لحد ما أوصل" to SilenceMessages,
        "اسكت الرسايل" to SilenceMessages,
        "وقف الواتساب" to SilenceMessages,
        // Road marks
        "رادار هنا" to MarkRadar,
        "في رادار هنا" to MarkRadar,
        "كاميرا سرعة" to MarkRadar,
        "مطب هنا" to MarkBump,
        "حفرة هنا" to MarkBump,
        // Theme
        "ثيم ليلي" to Theme(night = true),
        "خلي الشاشة نهاري" to Theme(night = false),
        "الوضع الليلي" to Theme(night = true),
        // Media
        "اللي بعده" to Media(MediaCmd.NEXT),
        "الأغنية اللي بعدها" to Media(MediaCmd.NEXT),
        "غير الأغنية" to Media(MediaCmd.NEXT),
        "اللي قبلها" to Media(MediaCmd.PREVIOUS),
        "وقف المزيكا" to Media(MediaCmd.PLAY_PAUSE),
        "شغل المزيكا" to Media(MediaCmd.PLAY_PAUSE),
        // Adhkar, screens, misc
        "شغّل الأذكار" to Adhkar,
        "أذكار الصباح" to Adhkar,
        "افتح العداد" to Open(HubScreen.SPEEDO),
        "وريني الرحلات" to Open(HubScreen.TRIPS),
        "الصيانة" to Open(HubScreen.MAINT),
        "افتح يوتيوب" to Open(HubScreen.VIDEO),
        "الشاشة الرئيسية" to Open(HubScreen.HOME),
        "افتح أندرويد أوتو" to OpenAndroidAuto,
        "الساعة كام" to WhatTime,
        "سرعتي كام" to MySpeed,
        "وضع الضيوف" to GuestOn,
        "اتصل بماما" to Call,
        "بتعمل ايه" to Help,
        // Answers
        "أيوه" to Yes,
        "ابعت" to Yes,
        "تمام" to Yes,
        "لأ" to No,
        "بلاش" to No,
        "خلاص" to Cancel,
        "إلغاء" to Cancel,
        "اسكت" to Cancel,
    )

    @Test fun everyPhrasingMatches() {
        val wrong = cases.mapNotNull { (said, want) ->
            val got = IntentMatcher.match(said)
            if (got == want) null else "«$said» → $got, want $want"
        }
        assertEquals("${wrong.size} of ${cases.size} wrong:\n" + wrong.joinToString("\n"), 0, wrong.size)
    }

    @Test fun atLeastSixtyPhrasings() = assert(cases.size >= 60)

    @Test fun nonsenseIsUnknown() {
        assertEquals(Unknown("بطاطس مقلية"), IntentMatcher.match("بطاطس مقلية"))
        assertEquals(Unknown(""), IntentMatcher.match("  ؟ "))
    }
}
