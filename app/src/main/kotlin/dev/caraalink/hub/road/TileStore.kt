package dev.caraalink.hub.road

import java.io.File

/**
 * The offline OSM cache: one small text file per tile in `filesDir/road/tiles/` (format: [TileCodec]); the
 * file's modified time is when the tile was fetched. Files, not Room, so the Hub database never grows with map
 * data and a cache wipe is one folder.
 */
class TileStore(private val dir: File) {

    init { dir.mkdirs() }

    fun readAll(): Map<TileKey, TileData> = files().mapNotNull { f ->
        val key = TileKey.parse(f.nameWithoutExtension) ?: return@mapNotNull null
        runCatching { key to TileCodec.decode(f.readText()) }.getOrNull()
    }.toMap()

    fun fetchedAt(key: TileKey): Long? = file(key).takeIf { it.exists() }?.lastModified()

    /** Written to a temp file first, so a crash mid-write never leaves half a tile. */
    fun write(key: TileKey, data: TileData, nowMs: Long) {
        val tmp = File(dir, "${key.id}.tmp")
        tmp.writeText(TileCodec.encode(data))
        val target = file(key)
        if (!tmp.renameTo(target)) {
            target.delete()
            tmp.renameTo(target)
        }
        target.setLastModified(nowMs)
    }

    /** Last refresh time over all tiles (null = never downloaded anything). */
    fun lastFetchMs(): Long? = files().maxOfOrNull { it.lastModified() }

    fun tileCount(): Int = files().size

    fun clear() = files().forEach { it.delete() }

    private fun files(): List<File> = dir.listFiles { f -> f.extension == EXT }?.toList().orEmpty()

    private fun file(key: TileKey) = File(dir, "${key.id}.$EXT")

    private companion object { const val EXT = "txt" }
}
