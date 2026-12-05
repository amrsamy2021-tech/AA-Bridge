package dev.caraalink.hub.ui.welcome

import android.graphics.Bitmap
import android.media.MediaMetadataRetriever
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
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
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

/** Amr's Flow turntable is clean for its first 6.2 s (frames 25-26 morph): only that part is used (PLAN §8 row 5). */
private const val CAR_CLEAN_MS = 6_200L
/** Frames taken from the clip. Enough for a smooth drag, small enough for memory (RGB_565, ~0.8 MB each). */
private const val CAR_FRAMES = 36
/** Frame width in pixels; the stage is about 900 px wide (PLAN §8 row 4). */
private const val CAR_FRAME_PX = 900
/** Auto-spin speed (PLAN §8 row 4d). */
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
        val span = minOf(durMs, CAR_CLEAN_MS)
        val params = MediaMetadataRetriever.BitmapParams().apply { preferredConfig = Bitmap.Config.RGB_565 }
        val got = ArrayList<ImageBitmap>(CAR_FRAMES)
        for (i in 0 until CAR_FRAMES) {
            val us = span * 1000L * i / CAR_FRAMES
            val bmp = runCatching {
                mmr.getScaledFrameAtTime(us, MediaMetadataRetriever.OPTION_CLOSEST, outW, outH, params)
            }.getOrNull() ?: continue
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

/** One auto-spin step: move [pos] by [dir] and bounce at either end. Returns the new position and direction. */
internal fun spinStep(pos: Int, dir: Int, count: Int): Pair<Int, Int> {
    if (count <= 1) return 0 to dir
    var d = if (dir >= 0) 1 else -1
    if (pos + d !in 0 until count) d = -d
    return (pos + d).coerceIn(0, count - 1) to d
}

/**
 * The car on a turntable (PLAN §8 row 4): it turns slowly by itself (ping-pong over the frames, [SPIN_FPS]); a horizontal
 * drag scrubs it, [DRAG_PX_PER_FRAME] per frame, and pauses the spin until the finger lifts. Edges fade
 * into the background on all four sides. The drag consumes its moves, so it never counts as the start tap.
 */
@Composable
fun CarTurntable(frames: List<ImageBitmap>, animate: Boolean, modifier: Modifier = Modifier) {
    if (frames.isEmpty()) return
    var pos by remember { mutableStateOf(0) }
    var dir by remember { mutableStateOf(1) }
    var dragging by remember { mutableStateOf(false) }
    var dragAcc by remember { mutableFloatStateOf(0f) }
    if (animate) {
        LaunchedEffect(dragging, frames.size) {
            if (dragging) return@LaunchedEffect
            while (true) {
                delay(1000L / SPIN_FPS)
                val (p, d) = spinStep(pos, dir, frames.size)
                pos = p; dir = d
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
                        pos = (pos + n).coerceIn(0, count - 1)
                        dragAcc -= n * DRAG_PX_PER_FRAME
                    }
                }
            }
            .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
            .drawWithContent {
                drawContent()
                val fade = listOf(Color.Transparent, Color.Black, Color.Black, Color.Transparent)
                drawRect(Brush.horizontalGradient(0f to fade[0], 0.16f to fade[1], 0.84f to fade[2], 1f to fade[3]), blendMode = BlendMode.DstIn)
                drawRect(Brush.verticalGradient(0f to fade[0], 0.14f to fade[1], 0.82f to fade[2], 1f to fade[3]), blendMode = BlendMode.DstIn)
            },
    ) {
        Image(frames[index], null, Modifier.matchParentSize(), contentScale = ContentScale.Crop)
    }
}
