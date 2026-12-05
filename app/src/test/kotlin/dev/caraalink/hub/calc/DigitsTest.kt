package dev.caraalink.hub.calc

import java.util.Locale
import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Test

class DigitsTest {
    @Test fun arabic_indic_to_western() {
        assertEquals("7:04 م", Digits.latinDigits("٧:٠٤ م"))
        assertEquals("47.3", Digits.latinDigits("٤٧٫٣"))
        assertEquals("1,290 كم", Digits.latinDigits("١٬٢٩٠ كم"))
        assertEquals("300 م", Digits.latinDigits("۳۰۰ م"))
        assertEquals("بعد 23 د · 4:57 م", Digits.latinDigits("بعد ٢٣ د · ٤:٥٧ م"))
        val plain = "72 كم/س"
        assertSame(plain, Digits.latinDigits(plain))
    }

    @Test fun latn_locale_formats_western_digits() {
        val l = Digits.latnLocale(Locale("ar", "EG"))
        assertEquals("latn", l.getUnicodeLocaleType("nu"))
        assertEquals("ar", l.language)
        assertEquals("1,234", Digits.latinDigits(String.format(l, "%,d", 1234)))
    }
}
