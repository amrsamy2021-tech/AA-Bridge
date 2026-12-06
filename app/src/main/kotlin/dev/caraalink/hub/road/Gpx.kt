package dev.caraalink.hub.road

import org.xml.sax.Attributes
import org.xml.sax.helpers.DefaultHandler
import java.io.InputStream
import javax.xml.XMLConstants
import javax.xml.parsers.SAXParserFactory

/**
 * Reads speed-camera lists shared as GPX files (car groups post them): every waypoint `<wpt lat lon>` becomes a
 * user camera. A number in the waypoint's name or description ("رادار 80", "Camera 60 km/h") becomes its limit.
 */
object Gpx {
    data class Point(val lat: Double, val lon: Double, val name: String?, val limitKmh: Int?)

    /** Waypoints in [input], or an empty list when it is not GPX. Never throws. */
    fun readWaypoints(input: InputStream): List<Point> = runCatching {
        val factory = SAXParserFactory.newInstance().apply {
            isNamespaceAware = false
            // A GPX file from the internet: no external entities, no DTDs (XXE).
            runCatching { setFeature(XMLConstants.FEATURE_SECURE_PROCESSING, true) }
            runCatching { setFeature("http://apache.org/xml/features/disallow-doctype-decl", true) }
            runCatching { setFeature("http://xml.org/sax/features/external-general-entities", false) }
        }
        val handler = Handler()
        factory.newSAXParser().parse(input, handler)
        handler.points
    }.getOrDefault(emptyList())

    private val NUMBER = Regex("""(?<!\d)(\d{2,3})(?!\d)""")

    /** "رادار 80" → 80. Only plausible limits (20..140) count, so "Camera #1234" does not. */
    fun limitIn(text: String?): Int? =
        text?.let { NUMBER.findAll(latin(it)).map { m -> m.value.toInt() }.firstOrNull { v -> v in 20..140 } }

    /** Arabic-Indic digits to 0-9, so "٨٠" reads as 80. */
    private fun latin(s: String) = buildString(s.length) {
        for (c in s) append(if (c in '٠'..'٩') '0' + (c - '٠') else c)
    }

    private class Handler : DefaultHandler() {
        val points = ArrayList<Point>()
        private var lat: Double? = null
        private var lon: Double? = null
        private var field: String? = null
        private val name = StringBuilder()
        private val desc = StringBuilder()

        override fun startElement(uri: String?, localName: String?, qName: String, attributes: Attributes) {
            when (qName.substringAfter(':')) {
                "wpt" -> {
                    lat = attributes.getValue("lat")?.toDoubleOrNull()
                    lon = attributes.getValue("lon")?.toDoubleOrNull()
                    name.clear()
                    desc.clear()
                }
                "name", "desc", "cmt" -> field = qName.substringAfter(':')
            }
        }

        override fun characters(ch: CharArray, start: Int, length: Int) {
            if (lat == null) return
            when (field) {
                "name" -> name.appendRange(ch, start, start + length)
                "desc", "cmt" -> desc.appendRange(ch, start, start + length)
            }
        }

        override fun endElement(uri: String?, localName: String?, qName: String) {
            when (qName.substringAfter(':')) {
                "name", "desc", "cmt" -> field = null
                "wpt" -> {
                    val la = lat
                    val lo = lon
                    if (la != null && lo != null && la in -90.0..90.0 && lo in -180.0..180.0) {
                        val n = name.toString().trim().ifEmpty { null }
                        points += Point(la, lo, n, limitIn(n) ?: limitIn(desc.toString()))
                    }
                    lat = null
                    lon = null
                }
            }
        }
    }
}
