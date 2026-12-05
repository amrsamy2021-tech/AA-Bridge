package dev.caraalink.hub.calc

import java.time.LocalTime

/** Welcome text helpers (PLAN §8 rows 2, 3 and 6). Pure, so C-5 and unit tests share them. */
object Greeting {
    /** True before 12:00: صباح الخير; from noon on: مساء الخير. */
    fun isMorning(t: LocalTime): Boolean = t.hour < 12

    /**
     * The travel dua (Sahih Muslim 1342), as in the Saudia recording Amr picked (PLAN §8 row 6), in seven
     * lines. Welcome shows the current line large and the next one small, advancing with the audio.
     */
    val DUA_LINES: List<String> = listOf(
        "اللَّهُ أَكْبَرُ، اللَّهُ أَكْبَرُ، اللَّهُ أَكْبَرُ",
        "سُبْحَانَ الَّذِي سَخَّرَ لَنَا هَٰذَا وَمَا كُنَّا لَهُ مُقْرِنِينَ، وَإِنَّا إِلَىٰ رَبِّنَا لَمُنْقَلِبُونَ",
        "اللَّهُمَّ إِنَّا نَسْأَلُكَ فِي سَفَرِنَا هَٰذَا الْبِرَّ وَالتَّقْوَىٰ، وَمِنَ الْعَمَلِ مَا تَرْضَىٰ",
        "اللَّهُمَّ هَوِّنْ عَلَيْنَا سَفَرَنَا هَٰذَا، وَاطْوِ عَنَّا بُعْدَهُ",
        "اللَّهُمَّ أَنْتَ الصَّاحِبُ فِي السَّفَرِ، وَالْخَلِيفَةُ فِي الْأَهْلِ",
        "اللَّهُمَّ إِنِّي أَعُوذُ بِكَ مِنْ وَعْثَاءِ السَّفَرِ، وَكَآبَةِ الْمَنْظَرِ، وَسُوءِ الْمُنْقَلَبِ فِي الْمَالِ وَالْأَهْلِ",
        "آيِبُونَ، تَائِبُونَ، عَابِدُونَ، لِرَبِّنَا حَامِدُونَ",
    )

    /** How long the dua takes when no audio paces it (about 4.5 s a line). */
    const val DUA_MS = 32_000L

    /**
     * Which line is being said [elapsedMs] into a [totalMs] recitation: even pacing by letters (harakat
     * not counted), so long lines get more time. [DUA_LINES].size once it is over.
     */
    fun lineAt(elapsedMs: Long, totalMs: Long = DUA_MS): Int {
        if (elapsedMs <= 0) return 0
        val weights = DUA_LINES.map { l -> l.count { it.isLetter() }.coerceAtLeast(1) }
        val target = elapsedMs.toDouble() / totalMs.coerceAtLeast(1) * weights.sum()
        var acc = 0
        weights.forEachIndexed { i, w -> acc += w; if (acc > target) return i }
        return DUA_LINES.size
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

    /**
     * Which line is being said at [positionMs] in a recording whose lines start at [startsMs] (PLAN §8 row 7).
     * Before the first mark it is line 0; after the last, the last line until the audio ends.
     */
    fun lineAtMarks(positionMs: Long, startsMs: List<Long>): Int =
        (startsMs.indexOfLast { it <= positionMs }).coerceIn(0, DUA_LINES.size - 1)
}
