package dev.caraalink.hub.voice

/**
 * Reads the first number said in a phrase: digits ("500", "ب500", "12.5") or Egyptian words
 * ("خمسميه", "ميتين وخمسين", "تلات تلاف", "عشرين ونص"). Input is folded text ([ArabicText.fold]).
 * Pure and table driven; unknown words end the number.
 */
object EgyptianNumbers {

    /** A number found in [words] from index [from] up to, not including, [until]. */
    data class Found(val value: Double, val from: Int, val until: Int)

    fun first(words: List<String>): Found? {
        var i = 0
        while (i < words.size) {
            val found = readAt(words, i)
            if (found != null) return found
            i++
        }
        return null
    }

    fun first(text: String): Double? = first(ArabicText.words(text))?.value

    private sealed interface Tok {
        data class Small(val v: Int) : Tok // 1..99
        data class Hundreds(val v: Int) : Tok // 100..900 said as one word
        data object Hundred : Tok // "ميه" after a unit: "خمس ميه"
        data class Thousands(val v: Int) : Tok // الف 1000, الفين 2000
        data object Thousand : Tok // "تلاف"/"الاف" after a unit
        data class Fraction(val v: Double) : Tok
        data class Digits(val v: Double) : Tok
    }

    private fun readAt(words: List<String>, start: Int): Found? {
        var total = 0.0
        var current = 0.0
        var fraction = 0.0
        var any = false
        var i = start
        while (i < words.size) {
            val w = words[i]
            if (w == "و" && any) { i++; continue }
            val tok = tokenOf(w, first = !any) ?: break
            when (tok) {
                is Tok.Digits -> { if (any) break; current = tok.v; any = true }
                is Tok.Small -> current += tok.v
                is Tok.Hundreds -> current += tok.v
                Tok.Hundred -> current = (if (current == 0.0) 1.0 else current) * 100
                is Tok.Thousands -> { total += (if (current == 0.0) 1.0 else current) * tok.v; current = 0.0 }
                Tok.Thousand -> { total += (if (current == 0.0) 1.0 else current) * 1000; current = 0.0 }
                is Tok.Fraction -> { if (!any) break; fraction = tok.v; i++; any = true; break }
            }
            any = true
            i++
        }
        if (!any) return null
        // A lone "و" at the end belongs to the next words, not to the number.
        var end = i
        while (end > start + 1 && words[end - 1] == "و") end--
        return Found(total + current + fraction, start, end)
    }

    private val digits = Regex("""\d+(?:[.,]\d+)?""")

    private fun tokenOf(raw: String, first: Boolean): Tok? {
        digits.find(raw)?.let { m ->
            // "ب500", "500ج", "500جنيه": digits glued to a short prefix or unit still count.
            if (raw.length - m.value.length <= 4) return Tok.Digits(m.value.replace(',', '.').toDouble())
        }
        wordTok(raw)?.let { return it }
        // "وخمسين", "بخمسميه": one clitic in front of a number word.
        if (raw.length > 2 && (raw[0] == 'و' || raw[0] == 'ب')) wordTok(raw.substring(1))?.let {
            if (first && raw[0] == 'و' && it is Tok.Fraction) return null
            return it
        }
        return null
    }

    private fun wordTok(w: String): Tok? = SMALL[w]?.let { Tok.Small(it) }
        ?: HUNDREDS[w]?.let { Tok.Hundreds(it) }
        ?: when (w) {
            "ميه", "مايه", "ميت", "مئه", "ماءه" -> Tok.Hundred
            "الف", "الاف", "تلاف", "اللاف" -> if (w == "الف") Tok.Thousands(1000) else Tok.Thousand
            "الفين", "الفان" -> Tok.Thousands(2000)
            "نص", "نصف" -> Tok.Fraction(0.5)
            "ربع" -> Tok.Fraction(0.25)
            else -> null
        }

    private val SMALL: Map<String, Int> = buildMap {
        fun put(v: Int, vararg ws: String) = ws.forEach { put(it, v) }
        put(1, "واحد", "واحده")
        put(2, "اتنين", "اثنين", "اثنان", "تنين")
        put(3, "تلاته", "تلات", "ثلاثه", "ثلاث")
        put(4, "اربعه", "اربع")
        put(5, "خمسه", "خمس")
        put(6, "سته", "ست", "سته")
        put(7, "سبعه", "سبع")
        put(8, "تمانيه", "تماني", "تمن", "ثمانيه", "ثماني")
        put(9, "تسعه", "تسع")
        put(10, "عشره", "عشر")
        put(11, "حداشر", "احداشر", "احدعشر")
        put(12, "اتناشر", "اطناشر", "اثناعشر")
        put(13, "تلتاشر", "ثلاثطاشر")
        put(14, "اربعتاشر", "اربعطاشر")
        put(15, "خمستاشر", "خمسطاشر", "خمستعشر")
        put(16, "ستاشر", "سطاشر")
        put(17, "سبعتاشر", "سبعطاشر")
        put(18, "تمنتاشر", "تمانتاشر", "تمنطاشر")
        put(19, "تسعتاشر", "تسعطاشر")
        put(20, "عشرين", "عشرون")
        put(30, "تلاتين", "ثلاثين")
        put(40, "اربعين")
        put(50, "خمسين")
        put(60, "ستين")
        put(70, "سبعين")
        put(80, "تمانين", "ثمانين")
        put(90, "تسعين")
    }

    private val HUNDREDS: Map<String, Int> = buildMap {
        fun put(v: Int, vararg ws: String) = ws.forEach { put(it, v) }
        put(200, "ميتين", "مايتين", "مئتين", "متين")
        put(300, "تلتميه", "تلاتميه", "ثلاثمايه", "ثلثمايه", "ثلاثمائه", "تلتمايه")
        put(400, "ربعميه", "اربعميه", "اربعمايه", "اربعمائه", "ربعمايه")
        put(500, "خمسميه", "خمسمايه", "خمسمائه", "خومسميه")
        put(600, "ستميه", "ستمايه", "ستمائه", "سيتميه")
        put(700, "سبعميه", "سبعمايه", "سبعمائه")
        put(800, "تمنميه", "تمانميه", "ثمانمايه", "ثمانمائه", "تمنمايه")
        put(900, "تسعميه", "تسعمايه", "تسعمائه")
    }
}
