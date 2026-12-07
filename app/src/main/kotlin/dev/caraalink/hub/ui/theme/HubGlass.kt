package dev.caraalink.hub.ui.theme

import android.graphics.BlurMaskFilter
import android.provider.Settings
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import dev.caraalink.hub.ui.LocalHubTicks

// "Night cockpit" building blocks (PLAN §9), drawn from the look's tokens so the daylight look shares them.
// Every Hub screen builds from these.

/** True when the user turned animations off (Settings → Accessibility): no sweeps, sheens or breathing. */
@Composable
fun rememberReducedMotion(): Boolean {
    val ctx = LocalContext.current
    return remember(ctx) {
        runCatching { Settings.Global.getFloat(ctx.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) == 0f }
            .getOrDefault(false)
    }
}

/** Ambient motion (sheen, breathing dot) runs only on a live, ticking screen without reduced motion. */
@Composable
fun rememberAmbientMotion(): Boolean = LocalHubTicks.current && !rememberReducedMotion()

/** A blurred, coloured shape under a panel: the glass shadow and the coloured glows. */
fun DrawScope.softShadow(
    color: Color, cornerRadius: Float, blur: Float, offsetY: Float = 0f, spread: Float = 0f,
    rectSize: Size = size, topLeft: Offset = Offset.Zero,
) {
    if (color.alpha <= 0f || blur <= 0f) return
    drawIntoCanvas { canvas ->
        val paint = androidx.compose.ui.graphics.Paint().asFrameworkPaint().apply {
            isAntiAlias = true
            this.color = color.toArgb()
            maskFilter = BlurMaskFilter(blur, BlurMaskFilter.Blur.NORMAL)
        }
        canvas.nativeCanvas.drawRoundRect(
            topLeft.x - spread, topLeft.y - spread + offsetY,
            topLeft.x + rectSize.width + spread, topLeft.y + rectSize.height + spread + offsetY,
            cornerRadius + spread, cornerRadius + spread, paint,
        )
    }
}

/**
 * The layered car-screen background: near-black vertical base, three soft light pools (accent two from
 * below, accent one top right, steel blue top left) and a faint 24 px dot grid that fades toward the edges.
 */
@Composable
fun HubBackground(modifier: Modifier = Modifier) {
    val c = Hub.colors
    Box(modifier.drawBehind { drawHubBackground(c) })
}

fun DrawScope.drawHubBackground(c: HubColors) {
    val w = size.width
    val h = size.height
    drawRect(Brush.verticalGradient(listOf(c.baseTop, c.baseBottom)))
    // Accent two from below: an ellipse ~1000 x 380 centred at (50%, 112%).
    scale(scaleX = 1f, scaleY = 0.38f, pivot = Offset(w / 2, h * 1.12f)) {
        drawCircle(Brush.radialGradient(listOf(c.accent2.copy(alpha = 0.20f * c.poolStrength), Color.Transparent), Offset(w / 2, h * 1.12f), 1000f),
            1000f, Offset(w / 2, h * 1.12f))
    }
    drawCircle(Brush.radialGradient(listOf(c.accent1.copy(alpha = 0.13f * c.poolStrength), Color.Transparent), Offset(w * 0.92f, -h * 0.05f), w * 0.42f),
        w * 0.42f, Offset(w * 0.92f, -h * 0.05f))
    drawCircle(Brush.radialGradient(listOf(c.poolTopLeft, Color.Transparent), Offset(w * 0.05f, 0f), w * 0.45f),
        w * 0.45f, Offset(w * 0.05f, 0f))
    // Dot grid, 1 px ink 5.5 % every 24 px, fading out toward the edges.
    val cx = w / 2
    val cy = h / 2
    val reach = maxOf(w, h) * 0.62f
    var y = 12f
    while (y < h) {
        var x = 12f
        while (x < w) {
            val d = kotlin.math.hypot(x - cx, y - cy) / reach
            val a = 0.055f * (1f - d).coerceIn(0f, 1f)
            if (a > 0.004f) drawRect(c.ink.copy(alpha = a), Offset(x, y), Size(1f, 1f))
            x += 24f
        }
        y += 24f
    }
}

/**
 * Glass panel (replaces the flat card). Gradient fill, 1 px gradient rim, top highlight, deep shadow.
 * [hot] makes it the active panel: coloured fill 30 % → 6 %, ring 55 %, coloured glow (next prayer, current trip).
 * The car runs API 29: no backdrop blur there, so the panel relies on its fill (PLAN §9 allows "else no blur").
 */
@Composable
fun HubGlass(
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null,
    hot: Color? = null,
    radius: Dp = HubDimens.CardRadius,
    contentAlignment: Alignment = Alignment.TopStart,
    content: @Composable BoxScope.() -> Unit,
) {
    var m = modifier.glass(Hub.colors.glass, hot, radius)
    if (onClick != null) m = m.hubClickable(onClick = onClick)
    Box(m, contentAlignment = contentAlignment, content = content)
}

/** The glass look as a modifier, for widgets that need their own layout; [style] is `Hub.colors.glass`. */
fun Modifier.glass(style: HubGlassStyle, hot: Color? = null, radius: Dp = HubDimens.CardRadius): Modifier = drawWithContent {
    val r = minOf(radius.toPx(), size.minDimension / 2)
    val cr = CornerRadius(r)
    // Shadows: 0 22 44 -18 deep and 0 2 6 contact; a hot panel also glows in its colour.
    softShadow(style.shadowDeep, r, blur = 22.dp.toPx(), offsetY = 22.dp.toPx(), spread = -18.dp.toPx())
    softShadow(style.shadowContact, r, blur = 3.dp.toPx(), offsetY = 2.dp.toPx())
    if (hot != null) softShadow(hot.copy(alpha = 0.45f * style.glowStrength), r, blur = 18.dp.toPx(), spread = 2.dp.toPx())
    val fill = if (hot != null) Brush.verticalGradient(listOf(hot.copy(alpha = 0.30f), hot.copy(alpha = 0.06f)))
    else Brush.verticalGradient(0f to style.fillTop, 0.55f to style.fillMid, 1f to style.fillBottom)
    // A solid base under the fill keeps panels readable over photos.
    drawRoundRect(style.base, cornerRadius = cr)
    drawRoundRect(fill, cornerRadius = cr)
    val clip = Path().apply { addRoundRect(RoundRect(0f, 0f, size.width, size.height, cr)) }
    clipPath(clip) { this@drawWithContent.drawContent() }
    val rim = if (hot != null) Brush.linearGradient(listOf(hot.copy(alpha = 0.55f), hot.copy(alpha = 0.35f)))
    else Brush.linearGradient(
        0f to style.rim[0], 0.35f to style.rim[1], 0.7f to style.rim[2], 1f to style.rim[3],
        start = Offset.Zero, end = Offset(size.width, size.height),
    )
    val sw = 1.dp.toPx()
    drawRoundRect(rim, Offset(sw / 2, sw / 2), Size(size.width - sw, size.height - sw), CornerRadius(r - sw / 2), style = Stroke(sw))
    // Inner top highlight.
    drawLine(
        Brush.horizontalGradient(listOf(Color.Transparent, style.highlight, Color.Transparent)),
        Offset(r, sw * 1.5f), Offset(size.width - r, sw * 1.5f), sw,
    )
}

/**
 * Glossy icon chip: rounded square (32 % radius), lit from the top left, top highlight, coloured glow below.
 * Dock colours: HubThemes.TileTrips/TilePrayer/TileVideo/TileMaint/TileFuel.
 */
@Composable
fun HubChip(icon: ImageVector, color: Color, modifier: Modifier = Modifier, size: Dp = 52.dp) {
    val art = if (size >= CLAY_MIN) clayRes(icon) else 0
    if (art != 0) {
        // Clay art (PLAN §8 row 15) is a full 3D object: drawn on its own, like the dock icons.
        Box(modifier.size(size), contentAlignment = Alignment.Center) {
            androidx.compose.foundation.Image(androidx.compose.ui.res.painterResource(art), null, Modifier.size(size * 1.15f))
        }
    } else {
        HubChipFrame(color, modifier, size) { HubIcon(icon, tint = Color.White, size = size * 0.5f) }
    }
}

/**
 * A dock/button icon whose art can be swapped without code: if `res/drawable-nodpi/hub_ic_<name>.png` exists
 * (now the clay set, PLAN §8 row 15)
 * (Amr's own 3D icons, shipped), it is drawn on its own; otherwise the line icon in a glossy chip.
 */
@Composable
fun HubChip(glyph: HubGlyph, color: Color, modifier: Modifier = Modifier, size: Dp = 52.dp) {
    val ctx = LocalContext.current
    val res = remember(glyph) { glyphRes(ctx, glyph) }
    if (res != 0) {
        // Amr's own icons are full 3D objects: drawn as they are, a little larger, without the colour chip.
        Box(modifier.size(size), contentAlignment = Alignment.Center) {
            androidx.compose.foundation.Image(
                androidx.compose.ui.res.painterResource(res), null, Modifier.size(size * 1.15f).testTag("hub_ic_${glyph.key}"),
            )
        }
    } else {
        HubChipFrame(color, modifier, size) { HubIcon(glyph.fallback, tint = Color.White, size = size * 0.5f) }
    }
}

/** The six swappable button glyphs; PNG name `hub_ic_<key>`. */
enum class HubGlyph(val key: String, val fallback: ImageVector) {
    TRIPS("trips", HubIcons.Route), PRAYER("prayer", HubIcons.Mosque), VIDEO("video", HubIcons.Play),
    MAINT("maint", HubIcons.Wrench), FUEL("fuel", HubIcons.Fuel), AA("aa", HubIcons.Aa),
    /** Car wallet (FEATURES-v3 F5): the clay calendar art. */
    WALLET("cal", HubIcons.Cal),
}

/** Resource id of `hub_ic_<key>` or 0. Looked up by name so the PNGs can arrive later without code changes. */
@android.annotation.SuppressLint("DiscouragedApi")
fun glyphRes(ctx: android.content.Context, glyph: HubGlyph): Int =
    ctx.resources.getIdentifier("hub_ic_${glyph.key}", "drawable", ctx.packageName)

/** A glyph for [glyph] outside a chip (e.g. on the Android Auto button): PNG if present, else the line icon. */
@Composable
fun HubGlyphIcon(glyph: HubGlyph, modifier: Modifier = Modifier, size: Dp = 28.dp, tint: Color = Color.White) {
    val ctx = LocalContext.current
    val res = remember(glyph) { glyphRes(ctx, glyph) }
    if (res != 0) androidx.compose.foundation.Image(androidx.compose.ui.res.painterResource(res), null, modifier.size(size))
    else HubIcon(glyph.fallback, modifier, tint = tint, size = size)
}

@Composable
private fun HubChipFrame(color: Color, modifier: Modifier, size: Dp, glyph: @Composable () -> Unit) {
    val glow = Hub.colors.glass.glowStrength
    Box(
        modifier.size(size).drawBehind {
            val r = this.size.minDimension * 0.32f
            softShadow(color.copy(alpha = 0.8f * glow), r, blur = this.size.minDimension * 0.28f, offsetY = this.size.minDimension * 0.12f, spread = -this.size.minDimension * 0.08f)
            drawRoundRect(
                Brush.radialGradient(
                    0f to lerp(color, Color.White, 0.25f), 0.55f to color, 1f to lerp(color.copy(alpha = 1f), Color.Black, 0.45f),
                    center = Offset(this.size.width * 0.30f, this.size.height * 0.15f), radius = this.size.minDimension * 1.1f,
                ),
                cornerRadius = CornerRadius(r),
            )
            drawRoundRect(
                Brush.verticalGradient(0f to Color.White.copy(alpha = 0.45f), 0.08f to Color.Transparent),
                cornerRadius = CornerRadius(r), style = Stroke(1.dp.toPx()),
            )
        },
        contentAlignment = Alignment.Center,
    ) { glyph() }
}

/**
 * Primary button / Android Auto tile: glossy radial colour from the top right, inner highlight, coloured glow,
 * and a slow light sheen every 5 s (off with reduced motion and in screenshots).
 */
@Composable
fun HubPrimaryButton(
    onClick: () -> Unit,
    color: Color,
    modifier: Modifier = Modifier,
    radius: Dp = HubDimens.CardRadius,
    sheen: Boolean = true,
    content: @Composable RowScope.() -> Unit,
) {
    val glass = Hub.colors.glass
    val moving = sheen && rememberAmbientMotion()
    val phase = if (moving) {
        rememberInfiniteTransition(label = "sheen").animateFloat(
            0f, 1f, infiniteRepeatable(tween(5000, easing = LinearEasing), RepeatMode.Restart), label = "sheen",
        ).value
    } else -1f
    Row(
        modifier
            .defaultMinSize(minWidth = HubDimens.MinTouch, minHeight = HubDimens.MinTouch)
            .drawWithContent {
                val r = minOf(radius.toPx(), size.minDimension / 2)
                softShadow(color.copy(alpha = 0.55f * glass.glowStrength), r, blur = 20.dp.toPx(), offsetY = 8.dp.toPx(), spread = -6.dp.toPx())
                drawRoundRect(
                    Brush.radialGradient(
                        0f to lerp(color, Color.White, 0.30f), 0.5f to color, 1f to lerp(color, Color.Black, glass.buttonShade),
                        center = Offset(size.width, 0f), radius = maxOf(size.width, size.height) * 1.1f,
                    ),
                    cornerRadius = CornerRadius(r),
                )
                val clip = Path().apply { addRoundRect(RoundRect(0f, 0f, size.width, size.height, CornerRadius(r))) }
                clipPath(clip) {
                    // Sheen: a diagonal light band crossing in the first 1.2 s of every 5 s.
                    val t = phase / 0.24f
                    if (t in 0f..1f) {
                        val x = -size.width * 0.3f + t * size.width * 1.6f
                        drawRect(
                            Brush.linearGradient(
                                listOf(Color.Transparent, Color.White.copy(alpha = 0.22f), Color.Transparent),
                                start = Offset(x - 60f, 0f), end = Offset(x + 60f, size.height * 0.3f),
                            ),
                        )
                    }
                    this@drawWithContent.drawContent()
                }
                drawRoundRect(
                    Brush.verticalGradient(0f to Color.White.copy(alpha = 0.35f), 0.25f to Color.White.copy(alpha = 0.04f), 1f to Color.Black.copy(alpha = 0.2f)),
                    cornerRadius = CornerRadius(r), style = Stroke(1.dp.toPx()),
                )
            }
            .hubClickable(onClick = onClick)
            .padding(horizontal = 24.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(16.dp, Alignment.CenterHorizontally),
        content = content,
    )
}

/** The "connected" dot: breathes over 2.4 s in accent one (still with reduced motion). */
@Composable
fun LiveDot(color: Color = Hub.colors.accent1, size: Dp = 10.dp, modifier: Modifier = Modifier) {
    val moving = rememberAmbientMotion()
    val breath = if (moving) {
        rememberInfiniteTransition(label = "live").animateFloat(
            0.35f, 1f, infiniteRepeatable(tween(1200), RepeatMode.Reverse), label = "live",
        ).value
    } else 0.7f
    Box(
        modifier.size(size * 2).drawBehind {
            val r = size.toPx() / 2
            drawCircle(color.copy(alpha = 0.35f * breath), r * (1.2f + breath * 0.8f))
            drawCircle(color, r)
        },
    )
}
