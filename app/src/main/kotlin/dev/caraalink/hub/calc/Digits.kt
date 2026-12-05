package dev.caraalink.hub.calc

import java.util.Locale

/**
 * Numbers are always Western digits (0-9) across the Hub, Arabic UI included (Amr, 2026-12-05): "72", "7:04",
 * never "٧٢". Use [latinDigits] on any text that may carry digits from the system (dates, Maps, ICU), and
 * [latnLocale] for any locale-aware formatter (NumberFormat, String.format with a locale).
 */
object Digits {
    /** Arabic-Indic (٠-٩) and Persian (۰-۹) digits to 0-9; Arabic decimal/thousands marks to "." and ",". */
    fun latinDigits(text: String): String {
        if (text.none { it in '٠'..'٩' || it in '۰'..'۹' || it == '٫' || it == '٬' }) return text
        return buildString(text.length) {
            for (c in text) append(
                when (c) {
                    in '٠'..'٩' -> '0' + (c - '٠')
                    in '۰'..'۹' -> '0' + (c - '۰')
                    '٫' -> '.'
                    '٬' -> ','
                    else -> c
                },
            )
        }
    }

    /** [locale] with Latin numbering ("ar-EG" → "ar-EG-u-nu-latn"), so formatters print 0-9. */
    fun latnLocale(locale: Locale): Locale =
        Locale.Builder().setLocale(locale).setUnicodeLocaleKeyword("nu", "latn").build()
}
