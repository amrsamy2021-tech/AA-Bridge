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
import dev.caraalink.hub.core.HubServices
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.coroutines.flow.first
import androidx.compose.runtime.snapshotFlow
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.BoxWithConstraints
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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.clickable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import dev.caraalink.hub.ui.theme.HubIcon
import dev.caraalink.hub.ui.theme.HubIcons
import dev.caraalink.hub.ui.theme.glass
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
import androidx.compose.ui.res.imageResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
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

/** Logo intro before the car stage (PLAN §8 row 4a). */
private const val INTRO_MS = 2_400L
/** Logo shrink to the top (row 4b). */
private const val SHRINK_MS = 1_100
private const val CAR_FADE_MS = 700
/** A picked car clip not decoded by then is skipped. */
private const val CAR_WAIT_MS = 4_000L
/** Loop length given to test-hook frames. */
private const val TEST_LOOP_MS = 4_000L
/** Safety: above this speed Welcome gives way to Home on its own (row 4c). */
const val WELCOME_AUTO_HOME_KMH = 10f
private const val LOGO_SIZE = 250
private const val LOGO_SMALL = 0.42f
private const val LOGO_TOP_Y = 62

/** Test hooks: car frames to show instead of decoding a clip (picked or shipped); no MP4 decoding under Robolectric. */
internal object WelcomeTestHooks {
    var carFrames: List<ImageBitmap>? = null
    /** False in tests that want Welcome without the shipped car (MP4 cannot be decoded under Robolectric). */
    var bundledCar: Boolean = true
}

/**
 * Welcome (PLAN §8 rows 1-6, 20, 21). The logo circle plays its intro; then the logo shrinks to the top and
 * the car turns a full 360 on a turntable under it (the brown X35 shipped in the app, or the clip picked on the phone,
 * `hub_welcome_car`), with the greeting and the travel-dua button below. The dua plays only when the button
 * is tapped (tap again to stop; leaving Welcome stops it), its seven lines shown one at a time.
 * Welcome stays until a tap (a drag on the car only turns it), except that it goes Home on its own once the
 * car is above [WELCOME_AUTO_HOME_KMH]. Static in screenshot tests (no ticks): final layout, dua half way.
 */
@Composable
fun WelcomeScreen(nav: HubNavigator) {
    val ctx = LocalContext.current
    val ticks = LocalHubTicks.current
    val settings = LocalHubSettings.current
    val prefs = remember { Ws2Prefs.read(PreferenceManager.getDefaultSharedPreferences(ctx)) }
    val now = rememberHubNow()
    val c = Hub.colors
    val drive by HubServices.drive.state.collectAsState()

    var left by remember { mutableStateOf(false) }
    fun goHome() { if (!left) { left = true; nav.go(HubScreen.HOME) } }
    val fast = drive.speedKmh > WELCOME_AUTO_HOME_KMH
    LaunchedEffect(fast) { if (fast) goHome() }

    // Car stage (rows 20, 27): the clip picked on the phone, else the shipped X35 360 (or the test hook).
    // The shipped clip has a still poster, so its stage shows at once; the clip decodes while the logo plays.
    val override = WelcomeTestHooks.carFrames
    val bundledCar = override == null && prefs.welcomeCar.isBlank() && WelcomeTestHooks.bundledCar
    val wantsCar = override != null || prefs.welcomeCar.isNotBlank() || bundledCar
    val poster = if (bundledCar) ImageBitmap.imageResource(R.drawable.hub_welcome_car_poster) else null
    val clip by produceState(override?.let { CarClip(it, TEST_LOOP_MS) }, prefs.welcomeCar) {
        if (override == null && wantsCar) value = CarClipDecoder.load(ctx, prefs.welcomeCar)
    }
    var carFailed by remember { mutableStateOf(false) }
    val carMode = wantsCar && !carFailed
    val shrink = remember { Animatable(if (ticks || !carMode) 0f else 1f) }
    val carAlpha = remember { Animatable(if (ticks && carMode) 0f else 1f) }

    // Dua (row 21): only on the button. Without audio (voice off, no Arabic TTS, tests) a timer paces the words.
    var duaOn by remember { mutableStateOf(!ticks) }
    var audioStarted by remember { mutableStateOf(false) }
    val audioLine by DuaPlayer.line.collectAsState()
    val audioPlaying by DuaPlayer.playing.collectAsState()
    val timer = remember { Animatable(if (ticks) 0f else 0.55f) }
    var runs by remember { mutableIntStateOf(0) }
    fun toggleDua() {
        if (duaOn && (if (audioStarted) audioPlaying else timer.value < 1f)) {
            DuaPlayer.stop(); duaOn = false; audioStarted = false
            return
        }
        DuaPlayer.stop()
        duaOn = true
        runs++
        audioStarted = prefs.duaVoice && DuaPlayer.playOncePerDrive(
            ctx, prefs.duaFile, prefs.duaTrimStartMs, prefs.duaTrimEndMs, bundled = prefs.duaBundled,
            lineStartsMs = prefs.lineStartsMs, force = true,
        )
    }
    // Leaving Welcome stops the dua (row 21).
    DisposableEffect(Unit) { onDispose { DuaPlayer.stop() } }

    if (ticks) {
        LaunchedEffect(Unit) {
            if (!wantsCar) return@LaunchedEffect
            delay(INTRO_MS)
            if (poster == null && clip == null) {
                // A picked clip with no poster, still decoding (or unreadable): wait a little, then do without it.
                withTimeoutOrNull(CAR_WAIT_MS) { snapshotFlow { clip != null }.first { it } }
                if (clip == null) { carFailed = true; return@LaunchedEffect }
            }
            shrink.animateTo(1f, tween(SHRINK_MS))
            carAlpha.animateTo(1f, tween(CAR_FADE_MS))
        }
        LaunchedEffect(runs) {
            if (runs > 0) { timer.snapTo(0f); timer.animateTo(1f, tween(Greeting.DUA_MS.toInt(), easing = LinearEasing)) }
        }
    }
    val duaPlaying = duaOn && (if (audioStarted) audioPlaying else timer.value < 1f)
    val total = Greeting.DUA_LINES.size
    val line = when {
        !duaOn -> -1
        audioStarted -> audioLine.coerceAtLeast(0)
        else -> Greeting.lineAt((timer.value * Greeting.DUA_MS).toLong())
    }
    val progress = if (audioStarted) line.toFloat() / total else timer.value
    val hello = stringResource(if (Greeting.isMorning(now.toLocalTime())) R.string.hub_good_morning else R.string.hub_good_evening)
    val greeting = if (settings.ownerName.isBlank()) hello else stringResource(R.string.hub_greeting_name, hello, settings.ownerName)

    BoxWithConstraints(
        Modifier.fillMaxSize().testTag("hub_welcome")
            .clickable(remember { MutableInteractionSource() }, indication = null) { goHome() },
        contentAlignment = Alignment.Center,
    ) {
        if (!carMode) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                LogoCircle(prefs.welcomeLogo, LOGO_SIZE.dp, animate = ticks)
                Spacer(Modifier.height(26.dp))
                Text(greeting, style = Hub.type.headline.numerals(), modifier = Modifier.testTag("welcome_greeting"))
                Spacer(Modifier.height(18.dp))
                DuaButton(duaPlaying, audioStarted && audioPlaying, ::toggleDua)
                if (duaOn) {
                    Spacer(Modifier.height(14.dp))
                    DuaLines(line)
                    Spacer(Modifier.height(12.dp))
                    DuaProgress(progress, Modifier.width(420.dp))
                }
                Spacer(Modifier.height(14.dp))
                Text(stringResource(R.string.hub_welcome_tap), style = Hub.type.caption, color = c.label)
            }
        } else {
            val topSpace = (LOGO_TOP_Y * 2).dp
            Column(
                Modifier.fillMaxSize().padding(bottom = 18.dp).graphicsLayer { alpha = carAlpha.value },
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Spacer(Modifier.height(topSpace))
                CarTurntable(clip, poster, animate = ticks, modifier = Modifier.fillMaxWidth(0.72f).weight(1f))
                Text(greeting, style = Hub.type.headline.numerals(), modifier = Modifier.testTag("welcome_greeting"))
                Spacer(Modifier.height(8.dp))
                if (duaOn) {
                    DuaLines(line, fontSize = 28)
                    Spacer(Modifier.height(8.dp))
                }
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                    DuaButton(duaPlaying, audioStarted && audioPlaying, ::toggleDua)
                    if (duaOn) DuaProgress(progress, Modifier.width(160.dp))
                    Text(stringResource(R.string.hub_welcome_tap_car), style = Hub.type.caption, color = c.label)
                }
            }
            // The logo: centred during its intro, then up to the top at 42 % (PLAN §8 row 4b).
            val t = shrink.value
            val startY = maxHeight / 2
            val centreY = startY + (LOGO_TOP_Y.dp - startY) * t
            val scale = 1f + (LOGO_SMALL - 1f) * t
            Box(Modifier.align(Alignment.TopCenter).offset(y = centreY - (LOGO_SIZE / 2).dp).graphicsLayer { scaleX = scale; scaleY = scale }) {
                LogoCircle(prefs.welcomeLogo, LOGO_SIZE.dp, animate = ticks)
            }
        }
        // Smart Welcome cards in the top corners (FEATURES-v3 F3), fading in with the car stage.
        if (settings.welcomeSmart) {
            WelcomeInfo(nav, Modifier.graphicsLayer { alpha = if (carMode) carAlpha.value else 1f })
        }
    }
}

/** "دعاء السفر ▶" (PLAN §8 row 21): big glass pill; tap plays the dua, tap again stops it. */
@Composable
private fun DuaButton(playing: Boolean, sound: Boolean, onClick: () -> Unit) {
    val c = Hub.colors
    val label = stringResource(R.string.hub_dua_button)
    val state = stringResource(if (playing) R.string.hub_on else R.string.hub_off)
    Row(
        Modifier.height(64.dp).clip(RoundedCornerShape(32.dp))
            .glass(hot = if (playing) c.accent2 else null, radius = 32.dp)
            .semantics { contentDescription = label; stateDescription = state }
            .clickable(onClick = onClick)
            .padding(horizontal = 26.dp)
            .testTag("welcome_dua_button"),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        if (playing) SoundBars(active = sound)
        Text(label, style = Hub.type.heading.copy(fontWeight = FontWeight.Bold), color = c.textStrong)
        Box(Modifier.size(38.dp).clip(CircleShape).background(if (playing) c.accent2 else Color.White.copy(alpha = 0.12f)), contentAlignment = Alignment.Center) {
            HubIcon(if (playing) HubIcons.Stop else HubIcons.Triangle, tint = Color.White, size = 20.dp)
        }
    }
}

@Composable
private fun DuaProgress(progress: Float, modifier: Modifier) {
    val c = Hub.colors
    Box(modifier.height(7.dp).clip(RoundedCornerShape(4.dp)).background(c.track).testTag("welcome_progress")) {
        Box(
            Modifier.fillMaxHeight().fillMaxWidth(progress.coerceIn(0f, 1f))
                .background(Brush.horizontalGradient(listOf(c.accent1, c.accent2))),
        )
    }
}

/**
 * The dua, one line at a time (PLAN §8 row 6): the line being said large and bright, the next one small
 * and dim under it. Before the audio starts the first line waits dim; after the end the last line stays.
 */
@Composable
private fun DuaLines(current: Int, fontSize: Int = 30) {
    val c = Hub.colors
    val lines = Greeting.DUA_LINES
    val shown = current.coerceIn(0, lines.size - 1)
    val started = current >= 0
    val big = Hub.type.heading.copy(fontSize = fontSize.sp, fontWeight = FontWeight.SemiBold, textAlign = TextAlign.Center)
    val small = Hub.type.body.copy(fontSize = (fontSize * 0.62f).sp, textAlign = TextAlign.Center)
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier.widthIn(max = 1000.dp).padding(horizontal = 24.dp).testTag("welcome_dua"),
    ) {
        Text(
            lines[shown], style = big, color = if (started) c.textStrong else c.muted.copy(alpha = 0.6f),
            maxLines = 2, modifier = Modifier.testTag("welcome_dua_line"),
        )
        Spacer(Modifier.height(6.dp))
        // Keeps its height on the last line so nothing jumps.
        Text(
            lines.getOrNull(shown + 1).orEmpty(), style = small, color = c.muted.copy(alpha = 0.55f), maxLines = 1,
            minLines = 1,
        )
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
