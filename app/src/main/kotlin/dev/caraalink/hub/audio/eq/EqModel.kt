package dev.caraalink.hub.audio.eq

/** The ten graphic-EQ bands (PLAN §8 row 28), 31 Hz to 16 kHz, each ±[MAX_DB]. */
object EqBands {
    val HZ: List<Int> = listOf(31, 62, 125, 250, 500, 1_000, 2_000, 4_000, 8_000, 16_000)
    val COUNT: Int = HZ.size
    const val MAX_DB = 12

    fun clamp(db: Int): Int = db.coerceIn(-MAX_DB, MAX_DB)

    /** "31", "1k", "16k": the axis labels under the curve. */
    fun label(index: Int): String = HZ[index].let { if (it >= 1_000) "${it / 1_000}k" else "$it" }

    /**
     * Upper edge of each band for DynamicsProcessing's pre-EQ (which takes cutoffs, not centres):
     * half an octave above the centre, and the top band runs to 20 kHz.
     */
    fun cutoffHz(index: Int): Float =
        if (index == COUNT - 1) 20_000f else (HZ[index] * Math.sqrt(2.0)).toFloat()
}

/** The prototype's presets; [key] is what the prefs store. Labels live in strings.xml (hub_eq_preset_<key>). */
enum class EqPreset(val key: String, val gains: List<Int>) {
    FLAT("flat", List(10) { 0 }),
    BASS("bass", listOf(7, 6, 5, 3, 1, 0, 0, 0, 1, 1)),
    TARAB("tarab", listOf(3, 3, 2, 0, -1, 1, 3, 4, 3, 2)),
    QURAN("quran", listOf(-3, -2, -1, 1, 3, 4, 4, 3, 1, 0)),
    ROCK("rock", listOf(5, 4, 2, -1, -2, -1, 2, 4, 5, 5)),
    POP("pop", listOf(-1, 1, 3, 4, 3, 0, -1, -1, 1, 2)),
    NIGHT("night", listOf(-2, -1, 0, 1, 2, 2, 1, -1, -3, -4)),
    CAR("car", listOf(4, 3, 1, 0, -1, 0, 1, 2, 3, 2)),
    ;

    companion object {
        /** "مظبوط للعربية": tuned for car speakers, the out-of-the-box sound. */
        val DEFAULT = CAR
        fun of(key: String?): EqPreset? = entries.firstOrNull { it.key == key }
    }
}

/**
 * Everything the user sets on the equalizer. Always valid: [normalized] clamps every field, so a bad pref
 * value can never reach the audio engine. [preset] is an [EqPreset.key] or [CUSTOM] once a band was dragged.
 */
data class EqSettings(
    val on: Boolean = true,
    val preset: String = EqPreset.DEFAULT.key,
    val bands: List<Int> = EqPreset.DEFAULT.gains,
    /** Bass boost knob, 0-100. */
    val bass: Int = 55,
    /** Loudness knob, 0-100. */
    val loudness: Int = 30,
    /** Surround knob, 0-100. */
    val surround: Int = 40,
    /** Raise the volume with speed to cover road noise. */
    val speedVolume: Boolean = true,
    /** -100 (all left) .. 100 (all right). */
    val balance: Int = 0,
) {
    fun normalized(): EqSettings = copy(
        preset = if (EqPreset.of(preset) != null) preset else CUSTOM,
        bands = List(EqBands.COUNT) { i -> EqBands.clamp(bands.getOrElse(i) { 0 }) },
        bass = bass.coerceIn(0, 100),
        loudness = loudness.coerceIn(0, 100),
        surround = surround.coerceIn(0, 100),
        balance = balance.coerceIn(-100, 100),
    )

    fun withPreset(p: EqPreset): EqSettings = copy(preset = p.key, bands = p.gains)

    /** Dragging one band point: the curve is now the user's own. */
    fun withBand(index: Int, db: Int): EqSettings {
        require(index in 0 until EqBands.COUNT) { "band $index" }
        return copy(preset = CUSTOM, bands = bands.toMutableList().also { it[index] = EqBands.clamp(db) })
    }

    companion object {
        const val CUSTOM = "custom"

        fun bandsToCsv(bands: List<Int>): String = bands.joinToString(",")

        /** Null unless it is exactly [EqBands.COUNT] whole numbers; values are clamped. */
        fun bandsFromCsv(csv: String?): List<Int>? {
            val parts = csv?.split(',')?.map { it.trim().toIntOrNull() } ?: return null
            if (parts.size != EqBands.COUNT || parts.any { it == null }) return null
            return parts.map { EqBands.clamp(it!!) }
        }
    }
}
