package dev.caraalink.hub.road

import dev.caraalink.hub.core.RestStopKind
import dev.caraalink.hub.drive.Geo
import java.util.Locale

/**
 * Compact text form of [TileData] for the offline cache: one line per item, roads as Google encoded polylines.
 * About a tenth of the Overpass JSON, and it loads without a JSON parser.
 *
 * ```
 * V|format
 * W|id|class|maxspeed|oneway(0/1)|polyline
 * C|id|lat|lon|direction|limit
 * P|id|kind|lat|lon|name
 * B|id|lat|lon
 * ```
 * A file without a V line is format 1 (before OSM bumps).
 * Empty field = null. A line that does not parse is skipped, so a newer format never crashes an older app.
 */
object TileCodec {
    private const val SEP = '|'

    /** 2 = OSM speed bumps (car test 4). */
    const val FORMAT = 2

    fun encode(t: TileData): String = buildString {
        line("V", FORMAT)
        for (w in t.ways) {
            line("W", w.id, w.roadClass.name, w.maxspeedKmh, if (w.oneway) 1 else 0, Geo.encodePolyline(w.points))
        }
        for (c in t.cameras) line("C", c.osmId, num(c.lat), num(c.lon), c.directionDeg, c.limitKmh)
        for (p in t.pois) line("P", p.id, p.kind.name, num(p.lat), num(p.lon), p.name?.let(::clean))
        for (b in t.bumps) line("B", b.osmId, num(b.lat), num(b.lon))
    }

    fun decode(text: String): TileData {
        val ways = ArrayList<RoadWay>()
        val cameras = ArrayList<Camera>()
        val pois = ArrayList<Poi>()
        val bumps = ArrayList<OsmBump>()
        var format = 1
        for (raw in text.lineSequence()) {
            // The polyline alphabet includes '|' (code 124), so it is always the last field: split at most into 6.
            val f = raw.split(SEP, limit = 6)
            runCatching {
                when (f[0]) {
                    "W" -> ways += RoadWay(f[1].toLong(), RoadClass.valueOf(f[2]), f[3].toIntOrNull(), f[4] == "1", Geo.decodePolyline(f[5]))
                    "C" -> cameras += Camera(f[1].toLong(), f[2].toDouble(), f[3].toDouble(), f[4].toFloatOrNull(), f[5].toIntOrNull())
                    "P" -> pois += Poi(f[1].toLong(), RestStopKind.valueOf(f[2]), f[5].ifEmpty { null }, f[3].toDouble(), f[4].toDouble())
                    "B" -> bumps += OsmBump(f[1].toLong(), f[2].toDouble(), f[3].toDouble())
                    "V" -> format = f[1].toInt()
                }
            }
        }
        return TileData(ways, cameras, pois, bumps, format)
    }

    private fun StringBuilder.line(vararg fields: Any?) {
        fields.joinTo(this, SEP.toString()) { it?.toString().orEmpty() }
        append('\n')
    }

    private fun num(d: Double) = String.format(Locale.US, "%.6f", d)

    private fun clean(s: String) = s.replace(SEP, '/').replace('\n', ' ').replace('\r', ' ')
}
