package dev.caraalink.hub.ui.welcome

import android.graphics.Bitmap
import android.media.MediaMetadataRetriever
import android.os.Build
import android.util.Log
import androidx.compose.foundation.Image
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import java.io.File
import kotlin.math.roundToInt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn

/** Frames taken from the clip. Enough for a smooth drag, small enough for memory (RGB_565, ~0.9 MB each). */
private const val CAR_FRAMES = 40
/** Frame width in pixels; the stage is about 900 px wide (PLAN §8 row 4). */
private const val CAR_FRAME_PX = 900
/** Auto-spin speed, forward (PLAN §8 rows 4d and 5). */
private const val SPIN_FPS = 8
/** Drag distance per frame (PLAN §8 row 4d). */
private const val DRAG_PX_PER_FRAME = 18f

/**
 * Frames of the user's car clip ([path], an MP4 picked on the phone), sent as they decode so the car can
 * appear before all of them are ready. Each emission is the list so far. Nothing is emitted for a missing
 * or unreadable file. Muted by nature: only pictures are read.
 */
fun carFrames(path: String): Flow<List<ImageBitmap>> = flow {
    val f = File(path).takeIf { path.isNotBlank() && it.canRead() } ?: return@flow
    val mmr = MediaMetadataRetriever()
    try {
        mmr.setDataSource(f.absolutePath)
        val durMs = mmr.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: return@flow
        val w = mmr.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH)?.toIntOrNull() ?: CAR_FRAME_PX
        val h = mmr.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT)?.toIntOrNull() ?: (CAR_FRAME_PX * 9 / 16)
        val outW = minOf(w, CAR_FRAME_PX)
        val outH = (h.toLong() * outW / w.coerceAtLeast(1)).toInt().coerceAtLeast(1)
        // The whole clip: Amr's turntable loops seamlessly (PLAN §8 row 5), so frame 0 follows the last one.
        val got = ArrayList<ImageBitmap>(CAR_FRAMES)
        for (i in 0 until CAR_FRAMES) {
            val us = durMs * 1000L * i / CAR_FRAMES
            val bmp = runCatching { frameAt(mmr, us, outW, outH) }.getOrNull() ?: continue
            got += bmp.asImageBitmap()
            // First frame alone so the car shows at once; then in small batches.
            if (got.size == 1 || got.size % 6 == 0) emit(got.toList())
        }
        if (got.isNotEmpty()) emit(got.toList())
    } catch (e: Exception) {
        Log.w("CarTurntable", "Car clip failed", e)
    } finally {
        runCatching { mmr.release() }
    }
}.flowOn(Dispatchers.IO)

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

/** Frame [pos] moved by [delta], wrapping around: the turntable is a loop. */
internal fun wrapFrame(pos: Int, delta: Int, count: Int): Int =
    if (count <= 0) 0 else Math.floorMod(pos + delta, count)

/**
 * The car on a turntable (PLAN §8 rows 4-5): it turns slowly by itself on a forward loop ([SPIN_FPS]); a horizontal
 * drag scrubs it, [DRAG_PX_PER_FRAME] per frame, and pauses the spin until the finger lifts. Edges fade
 * into the background on all four sides. The drag consumes its moves, so it never counts as the start tap.
 */
@Composable
fun CarTurntable(frames: List<ImageBitmap>, animate: Boolean, modifier: Modifier = Modifier) {
    if (frames.isEmpty()) return
    var pos by remember { mutableStateOf(0) }
    var dragging by remember { mutableStateOf(false) }
    var dragAcc by remember { mutableFloatStateOf(0f) }
    if (animate) {
        LaunchedEffect(dragging, frames.size) {
            if (dragging) return@LaunchedEffect
            while (true) {
                delay(1000L / SPIN_FPS)
                pos = wrapFrame(pos, 1, frames.size)
            }
        }
    }
    val count = frames.size
    val index = pos.coerceIn(0, count - 1)
    Box(
        modifier
            .testTag("welcome_car")
            .pointerInput(count) {
                detectHorizontalDragGestures(
                    onDragStart = { dragging = true; dragAcc = 0f },
                    onDragEnd = { dragging = false },
                    onDragCancel = { dragging = false },
                ) { change, dx ->
                    change.consume()
                    dragAcc += dx
                    val n = (dragAcc / DRAG_PX_PER_FRAME).roundToInt()
                    if (n != 0) {
                        // Finger to the right moves forward through the frames, to the left back.
                        pos = wrapFrame(pos, n, count)
                        dragAcc -= n * DRAG_PX_PER_FRAME
                    }
                }
            }
            .drawWithContent {
                // Own layer, so the fade masks only the car and the screen behind shows through.
                drawIntoCanvas { it.saveLayer(Rect(Offset.Zero, size), Paint()) }
                drawContent()
                val fade = listOf(Color.Transparent, Color.Black, Color.Black, Color.Transparent)
                drawRect(Brush.horizontalGradient(0f to fade[0], 0.16f to fade[1], 0.84f to fade[2], 1f to fade[3]), blendMode = BlendMode.DstIn)
                drawRect(Brush.verticalGradient(0f to fade[0], 0.14f to fade[1], 0.82f to fade[2], 1f to fade[3]), blendMode = BlendMode.DstIn)
                drawIntoCanvas { it.restore() }
            },
    ) {
        Image(frames[index], null, Modifier.matchParentSize(), contentScale = ContentScale.Crop)
    }
}
