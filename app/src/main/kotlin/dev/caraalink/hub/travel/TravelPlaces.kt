package dev.caraalink.hub.travel

/**
 * Destinations offered on the car without typing: Egypt's usual road-trip ends, city centres from OSM.
 * The phone can add any place by name (Geocoder); recent picks come first on the car.
 */
object TravelPlaces {
    val EGYPT: List<Place> = listOf(
        Place("الإسكندرية", GeoPoint(31.2001, 29.9187)),
        Place("العلمين الجديدة", GeoPoint(30.8318, 28.9542)),
        Place("مرسى مطروح", GeoPoint(31.3543, 27.2373)),
        Place("العين السخنة", GeoPoint(29.6000, 32.3167)),
        Place("الغردقة", GeoPoint(27.2579, 33.8116)),
        Place("الجونة", GeoPoint(27.3946, 33.6782)),
        Place("شرم الشيخ", GeoPoint(27.9158, 34.3300)),
        Place("دهب", GeoPoint(28.5091, 34.5136)),
        Place("رأس سدر", GeoPoint(29.5917, 32.7050)),
        Place("مرسى علم", GeoPoint(25.0676, 34.8790)),
        Place("الأقصر", GeoPoint(25.6872, 32.6396)),
        Place("أسوان", GeoPoint(24.0889, 32.8998)),
        Place("القاهرة", GeoPoint(30.0444, 31.2357)),
        Place("الإسماعيلية", GeoPoint(30.5965, 32.2715)),
        Place("بورسعيد", GeoPoint(31.2653, 32.3019)),
        Place("السويس", GeoPoint(29.9668, 32.5498)),
        Place("دمياط", GeoPoint(31.4165, 31.8133)),
        Place("المنصورة", GeoPoint(31.0409, 31.3785)),
        Place("طنطا", GeoPoint(30.7865, 31.0004)),
        Place("الزقازيق", GeoPoint(30.5877, 31.5020)),
        Place("الفيوم", GeoPoint(29.3084, 30.8428)),
        Place("المنيا", GeoPoint(28.1099, 30.7503)),
        Place("أسيوط", GeoPoint(27.1783, 31.1859)),
        Place("سوهاج", GeoPoint(26.5591, 31.6957)),
    )

    /** [recent] first (newest first, no repeats), then the bundled list without them. */
    fun forPicker(recent: List<Place>, max: Int = 18): List<Place> {
        val names = recent.map { it.name }.toSet()
        return (recent.distinctBy { it.name } + EGYPT.filterNot { it.name in names }).take(max)
    }

    /** "name|lat|lon" lines, newest first; used to keep recent picks in preferences. */
    fun encode(places: List<Place>): String =
        places.joinToString("\n") { "${it.name.replace('|', ' ').replace('\n', ' ')}|${it.point.lat}|${it.point.lon}" }

    fun decode(s: String?): List<Place> = s.orEmpty().lines().mapNotNull { line ->
        val p = line.split('|')
        if (p.size != 3) return@mapNotNull null
        val lat = p[1].toDoubleOrNull() ?: return@mapNotNull null
        val lon = p[2].toDoubleOrNull() ?: return@mapNotNull null
        if (p[0].isBlank() || lat !in -90.0..90.0 || lon !in -180.0..180.0) null else Place(p[0], GeoPoint(lat, lon))
    }

    /** Adds [p] to the front of [recent], keeping [keep] entries. */
    fun pushRecent(recent: List<Place>, p: Place, keep: Int = 6): List<Place> =
        (listOf(p) + recent.filterNot { it.name == p.name }).take(keep)
}
