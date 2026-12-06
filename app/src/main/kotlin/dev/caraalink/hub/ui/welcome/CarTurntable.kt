package dev.caraalink.hub.ui.welcome

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import kotlin.math.max
import kotlin.math.roundToInt

/** Drag distance per frame (PLAN §8 row 4d). */
private const val DRAG_PX_PER_FRAME = 18f
/** Poster → live clip crossfade (PLAN §8 row 27). */
private const val REVEAL_MS = 450

/**
 * The car on a turntable (PLAN §8 rows 4-5, 27). The [poster] (first pose, shipped as a still) shows at once;
 * when the decoded [clip] is ready it fades in over it and plays at its own speed, cross-blending neighbouring
 * frames every display frame. A horizontal drag scrubs it and pauses the play until the finger lifts; the drag
 * consumes its moves, so it never counts as the start tap. Edges fade into the background on all four sides.
 */
@Composable
fun CarTurntable(clip: CarClip?, poster: ImageBitmap?, animate: Boolean, modifier: Modifier = Modifier) {
    if (clip == null && poster == null) return
    var phase by remember { mutableFloatStateOf(0f) }
    var dragging by remember { mutableStateOf(false) }
    val reveal by animateFloatAsState(
        targetValue = if (clip != null) 1f else 0f,
        animationSpec = if (animate) tween(REVEAL_MS) else snap(),
        label = "carReveal",
    )
    if (animate && clip != null && !dragging) {
        LaunchedEffect(clip) {
            var last = withFrameNanos { it }
            while (true) {
                withFrameNanos { now ->
                    phase = TurntableMotion.advance(phase, (now - last) / 1_000_000f, clip.loopMs)
                    last = now
                }
            }
        }
    }
    Box(
        modifier
            .testTag("welcome_car")
            .pointerInput(clip) {
                val count = clip?.frames?.size ?: return@pointerInput
                detectHorizontalDragGestures(
                    onDragStart = { dragging = true },
                    onDragEnd = { dragging = false },
                    onDragCancel = { dragging = false },
                ) { change, dx ->
                    change.consume()
                    // Finger to the right moves forward through the clip, to the left back.
                    phase = TurntableMotion.drag(phase, dx, DRAG_PX_PER_FRAME, count)
                }
            }
            .drawWithContent {
                // Own layer, so the fade masks only the car and the screen behind shows through.
                drawIntoCanvas { it.saveLayer(Rect(Offset.Zero, size), Paint()) }
                if (reveal < 1f && poster != null) drawCropped(poster, 1f)
                if (clip != null && reveal > 0f) drawClipFrame(clip, phase, reveal)
                edgeFade()
                drawIntoCanvas { it.restore() }
            },
    )
}

/** The frame pair at [phase], the second blended over the first. Reads [phase] at draw time: no recomposition. */
private fun DrawScope.drawClipFrame(clip: CarClip, phase: Float, alpha: Float) {
    val (from, to, mix) = TurntableMotion.mixAt(phase, clip.frames.size)
    drawCropped(clip.frames[from], alpha)
    if (mix > 0.01f && to != from) drawCropped(clip.frames[to], alpha * mix)
}

/** ContentScale.Crop, centred. */
private fun DrawScope.drawCropped(img: ImageBitmap, alpha: Float) {
    val scale = max(size.width / img.width, size.height / img.height)
    val src = IntSize((size.width / scale).roundToInt().coerceAtMost(img.width), (size.height / scale).roundToInt().coerceAtMost(img.height))
    val srcOffset = IntOffset((img.width - src.width) / 2, (img.height - src.height) / 2)
    drawImage(img, srcOffset, src, dstSize = IntSize(size.width.roundToInt(), size.height.roundToInt()), alpha = alpha)
}

private fun DrawScope.edgeFade() {
    val fade = listOf(Color.Transparent, Color.Black, Color.Black, Color.Transparent)
    drawRect(Brush.horizontalGradient(0f to fade[0], 0.16f to fade[1], 0.84f to fade[2], 1f to fade[3]), blendMode = BlendMode.DstIn)
    drawRect(Brush.verticalGradient(0f to fade[0], 0.14f to fade[1], 0.82f to fade[2], 1f to fade[3]), blendMode = BlendMode.DstIn)
}
