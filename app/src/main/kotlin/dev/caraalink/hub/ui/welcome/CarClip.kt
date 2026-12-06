package dev.caraalink.hub.ui.welcome

import android.content.Context
import android.graphics.Bitmap
import android.media.MediaMetadataRetriever
import android.util.Log
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import dev.caraalink.R
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import kotlin.coroutines.coroutineContext

/** A decoded car loop: evenly spaced frames covering [loopMs] of clip. */
class CarClip(val frames: List<ImageBitmap>, val loopMs: Long) {
    init { require(frames.isNotEmpty()) { "a clip needs a frame" } }
}

/**
 * Decodes the Welcome car clip (PLAN §8 rows 20, 27) into a [CarClip], all at once and off the main thread,
 * so the turntable never starts on a half-decoded loop. Muted by nature: only pictures are read.
 * Any MP4 whose last frame flows into its first works; the shipped one is a full 360 of the brown X35.
 */
object CarClipDecoder {
    /** Frames kept: smooth with the cross-blend, ~0.45 MB each at 640x360 RGB_565. */
    private const val MAX_FRAMES = 48
    /** Frame width in pixels: the stage is ~900 px, the edge fade hides the softness. */
    private const val MAX_WIDTH = 640
    /** Frames decoded per call: bounds the memory of full-size frames in flight. */
    private const val BATCH = 4
    private const val TAG = "CarClip"

    /** [path] is a clip picked on the phone; blank = the X35 360 shipped in the app (res/raw/hub_welcome_car). */
    suspend fun load(context: Context, path: String): CarClip? = withContext(Dispatchers.IO) {
        val mmr = MediaMetadataRetriever()
        try {
            if (path.isBlank()) {
                context.applicationContext.resources.openRawResourceFd(R.raw.hub_welcome_car).use {
                    mmr.setDataSource(it.fileDescriptor, it.startOffset, it.length)
                }
            } else {
                val file = File(path).takeIf(File::canRead) ?: return@withContext null
                mmr.setDataSource(file.absolutePath)
            }
            decode(mmr)
        } catch (e: Exception) {
            Log.w(TAG, "Car clip failed", e)
            null
        } finally {
            runCatching { mmr.release() }
        }
    }

    /**
     * Decodes the clip front to back in small batches of consecutive frames (each batch decodes from the key
     * frame before it, so a short key-frame interval keeps this fast; the shipped clip has one every 6 frames)
     * and keeps [MAX_FRAMES] evenly spaced frames, scaled to [MAX_WIDTH].
     */
    private suspend fun decode(mmr: MediaMetadataRetriever): CarClip? {
        fun meta(key: Int) = mmr.extractMetadata(key)?.toLongOrNull()
        val durMs = meta(MediaMetadataRetriever.METADATA_KEY_DURATION)?.takeIf { it > 0 } ?: return null
        val total = meta(MediaMetadataRetriever.METADATA_KEY_VIDEO_FRAME_COUNT)?.toInt()?.takeIf { it > 0 } ?: return null
        val keep = TurntableMotion.keptFrames(total, MAX_FRAMES)
        val params = MediaMetadataRetriever.BitmapParams().apply { preferredConfig = Bitmap.Config.RGB_565 }
        val frames = ArrayList<ImageBitmap>(keep.size)
        var next = 0
        while (next < keep.size) {
            coroutineContext.ensureActive() // Welcome left: stop decoding
            val start = keep[next]
            val end = minOf(start + BATCH, total)
            val batch = mmr.getFramesAtIndex(start, end - start, params)
            batch.forEachIndexed { offset, bmp ->
                if (next < keep.size && keep[next] == start + offset) {
                    frames += scaled(bmp).also(Bitmap::prepareToDraw).asImageBitmap()
                    next++
                } else {
                    bmp.recycle()
                }
            }
        }
        return frames.takeIf { it.isNotEmpty() }?.let { CarClip(it, durMs) }
    }

    /** Down to [MAX_WIDTH] wide, keeping the aspect; the source is recycled when a copy is made. */
    private fun scaled(bmp: Bitmap): Bitmap {
        if (bmp.width <= MAX_WIDTH) return bmp
        val h = (bmp.height.toLong() * MAX_WIDTH / bmp.width).toInt().coerceAtLeast(1)
        return Bitmap.createScaledBitmap(bmp, MAX_WIDTH, h, true).also { if (it !== bmp) bmp.recycle() }
    }
}
