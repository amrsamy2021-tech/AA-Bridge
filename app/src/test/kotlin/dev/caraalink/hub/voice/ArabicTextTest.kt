package dev.caraalink.hub.voice

import org.junit.Assert.assertEquals
import org.junit.Test

class ArabicTextTest {
    @Test fun foldsSpellingVariants() {
        assertEquals("روحني", ArabicText.fold("روّحني"))
        assertEquals("الصلاه الجايه امتي", ArabicText.fold("الصلاةُ الجاية إمتى؟"))
        assertEquals("اقرا الرسايل", ArabicText.fold("اقرأ الرسائل!"))
        assertEquals("ب500", ArabicText.fold("بـ٥٠٠"))
        assertEquals("مسوول", ArabicText.fold("مسؤول"))
    }

    @Test fun stemsOneClitic() {
        assertEquals("بيت", ArabicText.stem("البيت"))
        assertEquals("شغل", ArabicText.stem("للشغل"))
        assertEquals("بيت", ArabicText.stem("بالبيت"))
        assertEquals("من", ArabicText.stem("من"))
    }
}
