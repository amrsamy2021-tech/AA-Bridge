package dev.caraalink.hub.calc

import java.time.LocalTime

/** Welcome text helpers (PLAN §8 rows 2 and 3). Pure, so C-5 and unit tests share them. */
object Greeting {
    /** True before 12:00: صباح الخير; from noon on: مساء الخير. */
    fun isMorning(t: LocalTime): Boolean = t.hour < 12

    /** دعاء الركوب (Az-Zukhruf 13-14), one entry per word so each can light up as it is spoken. */
    val DUA_WORDS: List<String> = (
        "سُبْحَانَ الَّذِي سَخَّرَ لَنَا هَٰذَا وَمَا كُنَّا لَهُ مُقْرِنِينَ " +
            "وَإِنَّا إِلَىٰ رَبِّنَا لَمُنْقَلِبُونَ"
        ).split(' ')

    /** Words of the first line; the rest go on the second line, as in the prototype. */
    const val DUA_FIRST_LINE = 8

    /** Length of the dua when spoken; Welcome stays this long (or until the audio really ends). */
    const val DUA_MS = 8_500L

    /** Which word is being spoken [elapsedMs] into a [totalMs] recitation (even pacing, by letters). */
    fun wordAt(elapsedMs: Long, totalMs: Long = DUA_MS): Int {
        if (elapsedMs <= 0) return 0
        val weights = DUA_WORDS.map { w -> w.count { it.isLetter() }.coerceAtLeast(1) }
        val target = elapsedMs.toDouble() / totalMs * weights.sum()
        var acc = 0
        weights.forEachIndexed { i, w -> acc += w; if (acc > target) return i }
        return DUA_WORDS.size
    }

    /**
     * The part of a [durationMs] recording to play, from the user's trim marks (PLAN §8 row 6).
     * A start past the end, or an end at or before the start, falls back to the whole recording side.
     */
    fun trimWindow(durationMs: Long, trimStartMs: Long, trimEndMs: Long): Pair<Long, Long> {
        val total = durationMs.coerceAtLeast(1L)
        val from = trimStartMs.takeIf { it in 1 until total } ?: 0L
        val to = trimEndMs.takeIf { it in (from + 1)..total } ?: total
        return from to to
    }

    /** Index of the word that contains character [charIndex] of the joined dua text (TTS range callbacks). */
    fun wordForChar(charIndex: Int): Int {
        var start = 0
        DUA_WORDS.forEachIndexed { i, w ->
            if (charIndex < start + w.length + 1) return i
            start += w.length + 1
        }
        return DUA_WORDS.size - 1
    }

    val DUA_TEXT: String get() = DUA_WORDS.joinToString(" ")
}
