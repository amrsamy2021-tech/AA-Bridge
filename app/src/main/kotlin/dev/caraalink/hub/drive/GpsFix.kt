package dev.caraalink.hub.drive

/**
 * One location sample, free of Android types so the whole drive engine runs on the plain JVM in tests.
 * [speedMps], [accuracyM] and [bearingDeg] are null when the provider did not report them.
 */
data class GpsFix(
    val timeMs: Long,
    val lat: Double,
    val lon: Double,
    val speedMps: Float? = null,
    val accuracyM: Float? = null,
    val bearingDeg: Float? = null,
)
