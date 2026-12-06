package dev.caraalink.hub.voice

/**
 * Folds spoken Egyptian Arabic, as a speech recognizer writes it, into one comparable form:
 * no diacritics or tatweel, one alef, ى→ي, ة→ه, ؤ→و, ئ→ي, Western digits, no punctuation, single spaces.
 * Pure; the intent matcher and its tests only ever see folded text.
 */
object ArabicText {

    private val diacritics = Regex("[ؐ-ًؚ-ٰٟۖ-ۭـ]")
    private val punctuation = Regex("[\\p{P}\\p{S}&&[^%.,]]")
    /** A dot or comma that is not a decimal point between two digits. */
    private val strayDot = Regex("""(?<!\d)[.,]|[.,](?!\d)""")
    private val spaces = Regex("\\s+")

    fun fold(text: String): String {
        val sb = StringBuilder(text.length)
        for (ch in diacritics.replace(text, "")) {
            sb.append(
                when (ch) {
                    'أ', 'إ', 'آ', 'ٱ' -> 'ا'
                    'ى' -> 'ي'
                    'ة' -> 'ه'
                    'ؤ' -> 'و'
                    'ئ' -> 'ي'
                    'گ' -> 'ك'
                    'ڤ' -> 'ف'
                    in '٠'..'٩' -> '0' + (ch - '٠')
                    in '۰'..'۹' -> '0' + (ch - '۰')
                    '،', '؛', '؟' -> ' '
                    '٫' -> '.'
                    else -> ch.lowercaseChar()
                },
            )
        }
        return spaces.replace(strayDot.replace(punctuation.replace(sb, " "), " "), " ").trim()
    }

    /** Folded words; a leading "و" or "ف" glued to a known word is left in place (the matcher checks both). */
    fun words(text: String): List<String> = fold(text).split(' ').filter { it.isNotEmpty() }

    /**
     * The word without one common clitic: و/ف (and), ب (with/for), ل (to), ال (the), and the joined forms
     * "وال", "بال", "لل". Used only as a second try when the plain word is not a keyword.
     */
    fun stem(word: String): String {
        for (p in PREFIXES) if (word.length - p.length >= 2 && word.startsWith(p)) return word.removePrefix(p)
        return word
    }

    private val PREFIXES = listOf("وال", "بال", "فال", "لل", "ال", "و", "ف", "ب", "ل")
}
