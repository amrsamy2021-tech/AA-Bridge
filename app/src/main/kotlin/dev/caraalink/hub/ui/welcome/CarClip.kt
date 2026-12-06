package dev.caraalink.hub.ui.welcome

import android.content.Context
import android.graphics.Bitmap
import android.media.MediaMetadataRetriever
import android.os.Build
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
 * Any MP4 that loops seamlessly works (a true 360, or a sway baked by tools/welcome-car/make_sway.py).
 */
object CarClipDecoder {
    /** Frames kept: smooth with the cross-blend, ~0.45 MB each at 640x360 RGB_565. */
    private const val MAX_FRAMES = 48
    /** Frame width in pixels; the shipped clip is 640 wide. */
    private const val MAX_WIDTH = 640
    private const val TAG = "CarClip"

    /** [path] is a clip picked on the phone; blank = the X35 sway shipped in the app (res/raw/hub_welcome_car). */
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

    private suspend fun decode(mmr: MediaMetadataRetriever): CarClip? {
        fun meta(key: Int) = mmr.extractMetadata(key)?.toLongOrNull()
        val durMs = meta(MediaMetadataRetriever.METADATA_KEY_DURATION)?.takeIf { it > 0 } ?: return null
        val w = meta(MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH)?.toInt() ?: MAX_WIDTH
        val h = meta(MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT)?.toInt() ?: (MAX_WIDTH * 9 / 16)
        val outW = minOf(w, MAX_WIDTH)
        val outH = (h.toLong() * outW / w.coerceAtLeast(1)).toInt().coerceAtLeast(1)
        val count = meta(MediaMetadataRetriever.METADATA_KEY_VIDEO_FRAME_COUNT)?.toInt()
            ?.coerceIn(1, MAX_FRAMES) ?: MAX_FRAMES
        val frames = ArrayList<ImageBitmap>(count)
        for (i in 0 until count) {
            coroutineContext.ensureActive() // Welcome left: stop decoding
            val bmp = runCatching { frameAt(mmr, durMs * 1000L * i / count, outW, outH) }.getOrNull() ?: continue
            bmp.prepareToDraw() // upload now, not on the first frame it is drawn
            frames += bmp.asImageBitmap()
        }
        return frames.takeIf { it.isNotEmpty() }?.let { CarClip(it, durMs) }
    }

    /** RGB_565 halves the memory where the API allows it (API 30); older phones get ARGB and a copy. */
    private fun frameAt(mmr: MediaMetadataRetriever, us: Long, w: Int, h: Int): Bitmap? =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            val params = MediaMetadataRetriever.BitmapParams().apply { preferredConfig = Bitmap.Config.RGB_565 }
            mmr.getScaledFrameAtTime(us, MediaMetadataRetriever.OPTION_CLOSEST, w, h, params)
        } else {
            mmr.getScaledFrameAtTime(us, MediaMetadataRetriever.OPTION_CLOSEST, w, h)?.let { argb ->
                argb.copy(Bitmap.Config.RGB_565, false).also { argb.recycle() }
            }
        }
}
