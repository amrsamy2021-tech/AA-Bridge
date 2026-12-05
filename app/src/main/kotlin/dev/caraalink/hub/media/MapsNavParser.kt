package dev.caraalink.hub.media

import android.graphics.Bitmap
import dev.caraalink.hub.core.NavStep

/**
 * The text fields of one posted notification, copied out of its extras so the parser runs on the JVM
 * (U-NV-1 feeds recorded fixtures straight into it).
 */
data class NotificationFields(
    val packageName: String,
    val ongoing: Boolean,
    val category: String? = null,
    val title: String? = null,
    val text: String? = null,
    val subText: String? = null,
    val bigText: String? = null,
    val icon: Bitmap? = null,
)

/**
 * Reads Google Maps' turn-by-turn notification. The layout follows what Maps posts while navigating
 * (see 3v1n0/GMapsParser, LGPL-3.0, facts only): title = distance to the next turn ("300 m", "٣٠٠ م"),
 * text = the instruction ("Turn right onto Al Tesaen St"), sub text = "8 min · 3.2 km · 9:31 PM", large icon
 * = the turn arrow. Some versions put "300 m – Turn right ..." in the title instead.
 * Anything it does not recognise gives null, never an exception: the turn card simply hides.
 */
object MapsNavParser {
    const val MAPS_PACKAGE = "com.google.android.apps.maps"

    private const val DIGITS = "[\\p{Nd}]+(?:[.,٫٬][\\p{Nd}]+)?"
    private val UNITS = listOf("km", "m", "mi", "ft", "yd", "كم", "م", "كيلومتر", "متر", "ميل", "قدم")
    private val DISTANCE = Regex("^\\s*$DIGITS\\s*(?:${UNITS.joinToString("|")})\\.?\\s*$", RegexOption.IGNORE_CASE)
    private val LEADING_DISTANCE =
        Regex("^\\s*($DIGITS\\s*(?:${UNITS.joinToString("|")}))\\.?\\s*[-–—·•:]\\s*(.+)$", RegexOption.IGNORE_CASE)
    private val SPLIT = Regex("\\s+[·•–—|-]\\s+")
    private val CLOCK = Regex("\\p{Nd}{1,2}[:٫.]\\p{Nd}{2}(?:\\s*(?:AM|PM|am|pm|ص|م))?")
    private val STREET_MARKERS = listOf(" onto ", " on ", " toward ", " towards ", " على ", " إلى ", " الى ", " باتجاه ", " نحو ", " في ")

    fun parse(n: NotificationFields): NavStep? = runCatching { parseOrNull(n) }.getOrNull()

    private fun parseOrNull(n: NotificationFields): NavStep? {
        if (!n.packageName.startsWith(MAPS_PACKAGE) || !n.ongoing) return null
        // Maps also posts other ongoing notifications (location sharing, downloads); their text is not a
        // distance and carries no arrival time, so they fall through to null below.
        val title = n.title?.clean()
        val text = (n.text ?: n.bigText)?.clean()
        if (title.isNullOrEmpty()) return null

        val (distance, instruction) = when {
            DISTANCE.matches(title) && !text.isNullOrEmpty() -> title to text
            LEADING_DISTANCE.matches(title) -> LEADING_DISTANCE.find(title)!!.destructured.let { (d, i) -> d.trim() to i.trim() }
            // Distance-less step ("Head north", "Arrived") only counts when the trip line proves this is navigation.
            !text.isNullOrEmpty() && etaOf(n.subText) != null && !DISTANCE.matches(text) -> null to title
            else -> return null
        }
        if (instruction.isBlank()) return null
        return NavStep(
            instruction = instruction,
            distance = distance,
            street = streetOf(instruction),
            eta = etaOf(n.subText),
            icon = n.icon,
        )
    }

    /** "8 min · 3.2 km · 9:31 PM" → "9:31 PM". */
    internal fun etaOf(line: String?): String? {
        val l = line?.clean() ?: return null
        val parts = l.split(SPLIT)
        val withClock = parts.lastOrNull { CLOCK.containsMatchIn(it) } ?: return null
        return CLOCK.find(withClock)?.value?.trim()
    }

    /** The street after "onto"/"على"/..., or null when the instruction names none. */
    internal fun streetOf(instruction: String): String? {
        val padded = " $instruction "
        for (m in STREET_MARKERS) {
            val i = padded.lastIndexOf(m)
            if (i >= 0) return padded.substring(i + m.length).trim().takeIf { it.isNotEmpty() }
        }
        return null
    }

    // Maps wraps text in bidi marks and non-breaking spaces.
    private fun String.clean(): String =
        replace(Regex("[\\u200E\\u200F\\u202A-\\u202E\\u2066-\\u2069]"), "").replace(' ', ' ').replace(' ', ' ').trim()
}
