package dev.caraalink.hub.ui.welcome

import android.graphics.BitmapFactory
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.clickable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.preference.PreferenceManager
import dev.caraalink.R
import dev.caraalink.hub.calc.Greeting
import dev.caraalink.hub.calc.Ws2Prefs
import dev.caraalink.hub.core.HubNavigator
import dev.caraalink.hub.core.HubScreen
import dev.caraalink.hub.ui.LocalHubSettings
import dev.caraalink.hub.ui.LocalHubTicks
import dev.caraalink.hub.ui.rememberHubNow
import dev.caraalink.hub.ui.theme.Hub
import dev.caraalink.hub.ui.theme.numerals
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

/** Safety cap: a TTS engine that never reports "done" must not keep the driver on Welcome. */
private const val MAX_WELCOME_MS = 15_000L

/**
 * Welcome (PLAN §8 rows 1-3): logo circle with its intro animation, greeting by time of day and owner
 * name, and the travel dua, spoken, with each word lighting up as it is said. Moves to Home when the dua
 * ends (~8.5 s) or on a tap; a tap does not cut the audio. Static in screenshot tests (no ticks).
 */
@Composable
fun WelcomeScreen(nav: HubNavigator) {
    val ctx = LocalContext.current
    val ticks = LocalHubTicks.current
    val settings = LocalHubSettings.current
    val prefs = remember { Ws2Prefs.read(PreferenceManager.getDefaultSharedPreferences(ctx)) }
    val now = rememberHubNow()
    val c = Hub.colors

    // Audio: started once per drive; when it does not start (voice off, already said, tests) a timer paces the words.
    val audioStarted = remember { ticks && prefs.duaVoice && DuaPlayer.playOncePerDrive(ctx, prefs.duaFile) }
    val audioWord by DuaPlayer.word.collectAsState()
    val audioPlaying by DuaPlayer.playing.collectAsState()
    val timer = remember { Animatable(if (ticks) 0f else 0.55f) }
    var left by remember { mutableStateOf(false) }
    fun goHome() { if (!left) { left = true; nav.go(HubScreen.HOME) } }

    if (ticks) {
        LaunchedEffect(Unit) {
            timer.animateTo(1f, tween(Greeting.DUA_MS.toInt(), easing = LinearEasing))
            // No audio, or audio that already ended (e.g. no Arabic voice on the phone): the timer decides.
            if (!audioStarted || !DuaPlayer.playing.value) goHome()
        }
        if (audioStarted) {
            LaunchedEffect(audioPlaying) {
                // A real recitation ran to its end: leave now (it may be a little longer or shorter than 8.5 s).
                if (!audioPlaying && audioWord >= Greeting.DUA_WORDS.size && timer.value > 0.5f) goHome()
            }
            LaunchedEffect(Unit) { delay(MAX_WELCOME_MS); goHome() }
        }
    }
    val total = Greeting.DUA_WORDS.size
    val word = if (audioStarted) audioWord.coerceAtLeast(0) else Greeting.wordAt((timer.value * Greeting.DUA_MS).toLong())
    val progress = if (audioStarted) word.toFloat() / total else timer.value

    Box(
        Modifier.fillMaxSize().testTag("hub_welcome")
            .clickable(remember { MutableInteractionSource() }, indication = null) { goHome() },
        contentAlignment = Alignment.Center,
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            LogoCircle(prefs.welcomeLogo, 250.dp, animate = ticks)
            Spacer(Modifier.height(26.dp))
            val hello = stringResource(if (Greeting.isMorning(now.toLocalTime())) R.string.hub_good_morning else R.string.hub_good_evening)
            Text(
                if (settings.ownerName.isBlank()) hello else stringResource(R.string.hub_greeting_name, hello, settings.ownerName),
                style = Hub.type.headline.numerals(), modifier = Modifier.testTag("welcome_greeting"),
            )
            Spacer(Modifier.height(14.dp))
            DuaText(word)
            Spacer(Modifier.height(16.dp))
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                SoundBars(active = audioStarted && audioPlaying)
                Text(stringResource(R.string.hub_dua_title), style = Hub.type.label, color = c.subtle)
            }
            Spacer(Modifier.height(12.dp))
            Box(Modifier.width(420.dp).height(7.dp).clip(RoundedCornerShape(4.dp)).background(c.track).testTag("welcome_progress")) {
                Box(
                    Modifier.fillMaxHeight().fillMaxWidth(progress.coerceIn(0f, 1f))
                        .background(Brush.horizontalGradient(listOf(c.accent1, c.accent2))),
                )
            }
            Spacer(Modifier.height(14.dp))
            Text(stringResource(R.string.hub_welcome_tap), style = Hub.type.caption, color = c.label)
        }
    }
}

/** The dua on two lines: said words bright, the current one in accent, the rest dim. */
@Composable
private fun DuaText(current: Int) {
    val c = Hub.colors
    val words = Greeting.DUA_WORDS
    fun line(from: Int, to: Int) = buildAnnotatedString {
        for (i in from until to) {
            val color = when {
                i < current -> c.textStrong
                i == current -> c.accent1
                else -> c.muted.copy(alpha = 0.6f)
            }
            withStyle(SpanStyle(color = color)) { append(words[i]) }
            if (i < to - 1) append(' ')
        }
    }
    val style = Hub.type.heading.copy(fontSize = 30.sp, fontWeight = FontWeight.SemiBold, textAlign = TextAlign.Center)
    Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.testTag("welcome_dua")) {
        Text(line(0, Greeting.DUA_FIRST_LINE), style = style)
        Text(line(Greeting.DUA_FIRST_LINE, words.size), style = style)
    }
}

/** Four little bars that bounce while the dua is being spoken. */
@Composable
private fun SoundBars(active: Boolean) {
    val c = Hub.colors
    val phase = if (active) {
        rememberInfiniteTransition(label = "bars").animateFloat(0f, 1f, infiniteRepeatable(tween(700, easing = LinearEasing)), label = "p").value
    } else 0.5f
    Canvas(Modifier.size(width = 26.dp, height = 20.dp)) {
        val w = size.width / 7
        for (i in 0 until 4) {
            val h = size.height * (0.35f + 0.65f * kotlin.math.abs(kotlin.math.sin((phase + i * 0.27f) * Math.PI.toFloat())))
            drawLine(c.accent2, Offset(w * (2 * i + 0.5f), size.height), Offset(w * (2 * i + 0.5f), size.height - h), w, StrokeCap.Round)
        }
    }
}

/**
 * The glowing circle (PLAN §8 row 1): pops in (0.9 s, overshoot) and an accent arc orbits the ring (2.4 s per
 * turn). [logoPath] is the image the user picked on the phone (Amr: the red BAIC wordmark): shown ~170 px wide
 * with a soft red glow, revealed left to right by a clip wipe (0.15 s to 1.6 s, the four letters' stagger).
 * Without one, a neutral steering-wheel mark turns in from 70° on Y with one light sweep. No brand art in the repo.
 */
@Composable
private fun LogoCircle(logoPath: String, size: Dp, animate: Boolean) {
    val c = Hub.colors
    val pop = remember { Animatable(if (animate) 0f else 1f) }
    val turn = remember { Animatable(if (animate) 70f else 0f) }
    val sweep = remember { Animatable(if (animate) -0.4f else 1.4f) }
    val wipe = remember { Animatable(if (animate) 0f else 1f) }
    if (animate) {
        LaunchedEffect(Unit) { delay(150); wipe.animateTo(1f, tween(1450, easing = LinearEasing)) }
        LaunchedEffect(Unit) { pop.animateTo(1f, tween(900, easing = { t -> overshoot(t) })) }
        LaunchedEffect(Unit) { delay(200); turn.animateTo(0f, tween(1100)) }
        LaunchedEffect(Unit) { delay(1300); sweep.animateTo(1.4f, tween(900, easing = LinearEasing)) }
    }
    val orbit = if (animate) {
        rememberInfiniteTransition(label = "orbit").animateFloat(0f, 360f, infiniteRepeatable(tween(2400, easing = LinearEasing), RepeatMode.Restart), label = "o").value
    } else 300f
    val logo by produceState<ImageBitmap?>(null, logoPath) { value = loadLogo(logoPath) }
    val glow = if (logo != null) LogoRed else c.accent2

    Box(
        Modifier.size(size).graphicsLayer { scaleX = pop.value; scaleY = pop.value }.testTag("welcome_logo"),
        contentAlignment = Alignment.Center,
    ) {
        Canvas(Modifier.fillMaxSize()) {
            val r = this.size.minDimension / 2
            drawCircle(Brush.radialGradient(listOf(glow.copy(alpha = 0.35f), Color.Transparent), center, r), r)
            drawCircle(Brush.radialGradient(0f to Color(0xFF16222E), 0.6f to Color(0xFF070B10), 1f to Color(0xFF030508), center = center, radius = r * 0.84f), r * 0.84f)
            if (logo != null) drawCircle(Brush.radialGradient(listOf(LogoRed.copy(alpha = 0.22f), Color.Transparent), center, r * 0.6f), r * 0.6f)
            drawCircle(glow.copy(alpha = 0.18f), r * 0.84f, style = Stroke(3f))
            rotate(orbit) {
                drawArc(
                    Brush.sweepGradient(listOf(Color.Transparent, c.accent2, c.accent1), center), 0f, 110f, false,
                    topLeft = Offset(center.x - r * 0.88f, center.y - r * 0.88f),
                    size = androidx.compose.ui.geometry.Size(r * 1.76f, r * 1.76f),
                    style = Stroke(6f, cap = StrokeCap.Round),
                )
            }
        }
        val mark = Modifier.size(size * 0.52f)
            .graphicsLayer {
                rotationY = turn.value; cameraDistance = 12f * density
                compositingStrategy = CompositingStrategy.Offscreen // so the sweep lights only the mark
            }
            .drawWithContent {
                drawContent()
                // One light band crossing the mark, only while it moves.
                if (sweep.value > -0.3f && sweep.value < 1.3f) {
                    val x = sweep.value * this.size.width
                    val band = this.size.width * 0.22f
                    clipRect(left = x - band, right = x + band) {
                        drawRect(
                            Brush.horizontalGradient(
                                listOf(Color.Transparent, Color.White.copy(alpha = 0.45f), Color.Transparent),
                                startX = x - band, endX = x + band,
                            ),
                            blendMode = BlendMode.SrcAtop,
                        )
                    }
                }
            }
        val img = logo
        if (img != null) {
            // Left-to-right wipe (physical left, also in RTL: it is how the wordmark reads).
            Image(
                img, null,
                Modifier.width(170.dp).testTag("welcome_picked_logo").drawWithContent {
                    clipRect(right = this.size.width * wipe.value) { this@drawWithContent.drawContent() }
                },
                contentScale = ContentScale.Fit,
            )
        } else {
            NeutralMark(mark)
        }
    }
}

/** BAIC red, brightened for the dark screen (PLAN §8 row 1). */
private val LogoRed = Color(0xFFE0463A)

private fun overshoot(t: Float, tension: Float = 2f): Float {
    val x = t - 1f
    return x * x * ((tension + 1) * x + tension) + 1f
}

/** A chrome steering wheel: the neutral logo shipped with the app. */
@Composable
private fun NeutralMark(modifier: Modifier) {
    val chrome = Brush.linearGradient(listOf(Color(0xFFF4F7FA), Color(0xFF8C99A6), Color(0xFFE2E8EE), Color(0xFF6B7783)))
    Canvas(modifier.padding(6.dp).testTag("welcome_neutral_logo")) {
        val r = size.minDimension / 2
        val w = r * 0.16f
        drawCircle(chrome, r - w / 2, style = Stroke(w))
        drawCircle(chrome, r * 0.2f)
        // three spokes: left, right, bottom
        drawLine(chrome, Offset(center.x - r + w, center.y), Offset(center.x - r * 0.2f, center.y), w * 0.8f, StrokeCap.Round)
        drawLine(chrome, Offset(center.x + r * 0.2f, center.y), Offset(center.x + r - w, center.y), w * 0.8f, StrokeCap.Round)
        drawLine(chrome, Offset(center.x, center.y + r * 0.2f), Offset(center.x, center.y + r - w), w * 0.8f, StrokeCap.Round)
    }
}

private suspend fun loadLogo(path: String): ImageBitmap? = if (path.isBlank()) null else withContext(Dispatchers.IO) {
    runCatching {
        val f = File(path).takeIf { it.canRead() } ?: return@runCatching null
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(f.path, bounds)
        var sample = 1
        while (bounds.outWidth / (sample * 2) >= 512 && bounds.outHeight / (sample * 2) >= 512) sample *= 2
        BitmapFactory.decodeFile(f.path, BitmapFactory.Options().apply { inSampleSize = sample })?.asImageBitmap()
    }.getOrNull()
}
