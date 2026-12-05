package dev.caraalink.hub.drive

/** Loads a recorded 1 Hz GPS fixture from src/test/resources/fixtures/gps, with the reference values in its header. */
class GpsFixture(val fixes: List<GpsFix>, val ref: Map<String, Double>) {
    val refKm: Double get() = ref.getValue("ref_km")
    val refMaxKmh: Double get() = ref.getValue("ref_max_kmh")

    companion object {
        fun load(name: String): GpsFixture {
            val text = requireNotNull(GpsFixture::class.java.classLoader!!.getResource("fixtures/gps/$name")) {
                "missing fixture $name"
            }.readText()
            val ref = HashMap<String, Double>()
            val fixes = ArrayList<GpsFix>()
            for (line in text.lineSequence()) {
                when {
                    line.isBlank() -> Unit
                    line.startsWith("#") -> Regex("""(\w+)=([\d.]+)""").findAll(line).forEach {
                        ref[it.groupValues[1]] = it.groupValues[2].toDouble()
                    }
                    line.startsWith("t_ms") -> Unit
                    else -> {
                        val c = line.split(',')
                        fixes += GpsFix(c[0].toLong(), c[1].toDouble(), c[2].toDouble(), c[3].toFloat(), c[4].toFloat(), c[5].toFloat())
                    }
                }
            }
            return GpsFixture(fixes, ref)
        }
    }
}

/** Plays fixes into an engine with a 1 s tick between them, like LiveDriveSource does on the phone. */
fun DriveEngine.replay(fixes: List<GpsFix>, onEvents: (GpsFix, DriveEngine.Events) -> Unit = { _, _ -> }) {
    var last: Long? = null
    for (f in fixes) {
        last?.let { var t = it + 1_000; while (t < f.timeMs) { onEvents(f, tick(t)); t += 1_000 } }
        onEvents(f, onFix(f))
        last = f.timeMs
    }
}
