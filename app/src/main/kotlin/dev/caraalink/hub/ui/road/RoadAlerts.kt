package dev.caraalink.hub.ui.road

import android.content.Context
import android.content.Intent
import android.content.SharedPreferences
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.AbsoluteAlignment
import androidx.preference.PreferenceManager
import dev.caraalink.hub.core.HubSettings.AaLayout
import dev.caraalink.hub.ui.aa.AaLayouts
import dev.caraalink.hub.ui.aa.AaSplitSide
import android.net.Uri
import android.util.Log
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import kotlinx.coroutines.delay
import androidx.compose.foundation.border
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.caraalink.R
import dev.caraalink.hub.core.FatigueAlert
import dev.caraalink.hub.core.FatigueReason
import dev.caraalink.hub.core.HazardAhead
import dev.caraalink.hub.core.HazardSource
import dev.caraalink.hub.core.RestStop
import dev.caraalink.hub.core.HubServices
import dev.caraalink.hub.core.RestStopKind
import dev.caraalink.hub.core.RoadState
import dev.caraalink.hub.road.RoadPhrases
import dev.caraalink.hub.ui.LocalHubSettings
import dev.caraalink.hub.ui.speedo.LocalAlertMute
import dev.caraalink.hub.ui.theme.Hub
import dev.caraalink.hub.ui.theme.HubGlass
import dev.caraalink.hub.ui.theme.HubIcon
import dev.caraalink.hub.ui.theme.HubIcons
import dev.caraalink.hub.ui.theme.HubPrimaryButton
import dev.caraalink.hub.ui.theme.hubClickable
import dev.caraalink.hub.ui.theme.localDigits
import dev.caraalink.hub.ui.theme.numerals
import dev.caraalink.hub.ui.theme.tightLine
import kotlinx.coroutines.launch
import java.util.Locale

// Road-safety alerts on the car screen (WS7, FEATURES-v3 F8–F10, mockups 02 / 10 / 12): over every Hub screen
// and over Android Auto. Cards without buttons take no touches, so the map under them still pans.

/** Amber for bumps and the rest alert (the mockups' warning colour). */
private val Amber = Color(0xFFF5A623)

/**
 * Every road alert, drawn inside a Box that fills the screen, under the over-speed warning: camera and bump
 * cards at the top, the rest alert in the middle, the "saved" toast with «تراجع» at the bottom.
 */
@Composable
fun BoxScope.RoadAlertHost(overAndroidAuto: Boolean = false) {
    val live by HubServices.road.road.collectAsState()
    // «طوارئ» (car test 4): no camera, bump or rest card; the "saved" toast still confirms a pin the driver tapped.
    val emergency = LocalAlertMute.current.state.collectAsState().value.emergency
    val road = if (emergency) RoadState(justAddedCameraId = live.justAddedCameraId) else live
    val s = LocalHubSettings.current
    val scope = rememberCoroutineScope()
    val ctx = LocalContext.current
    // In split, keep the cards over Android Auto's part of the screen, clear of the sidebar.
    val area = if (overAndroidAuto && s.aaLayout == AaLayout.SPLIT) {
        val corner = if (rememberAaSplitSide() == AaSplitSide.AA_LEFT) AbsoluteAlignment.CenterLeft else AbsoluteAlignment.CenterRight
        Modifier.align(corner).fillMaxHeight().fillMaxWidth(AaLayouts.SPLIT_AA_FRACTION)
    } else {
        Modifier.matchParentSize()
    }
    Box(area) {
        RoadAlerts(
            road = road,
            warnM = s.cameraWarnM,
            onNotABump = { id -> scope.launch { HubServices.road.notABump(id) } },
            onUndo = { id -> scope.launch { HubServices.road.undoAddCamera(id) } },
            onSnooze = HubServices.road::snoozeFatigue,
            onStop = HubServices.road::dismissFatigue,
            onTakeMe = { stop -> navigateTo(ctx, stop.lat, stop.lon); HubServices.road.dismissFatigue() },
        )
    }
}

/** Which side Android Auto is on in split (WS3's `hub_aa_split_side`), following live swaps. */
@Composable
private fun rememberAaSplitSide(): AaSplitSide {
    val prefs = PreferenceManager.getDefaultSharedPreferences(LocalContext.current)
    var side by remember { mutableStateOf(AaSplitSide.read(prefs)) }
    DisposableEffect(prefs) {
        val listener = SharedPreferences.OnSharedPreferenceChangeListener { p, key ->
            if (key == AaSplitSide.PREF) side = AaSplitSide.read(p)
        }
        prefs.registerOnSharedPreferenceChangeListener(listener)
        onDispose { prefs.unregisterOnSharedPreferenceChangeListener(listener) }
    }
    return side
}

/** Stateless: what [RoadAlertHost] draws for [road]. Screenshot tests call this directly. */
@Composable
fun BoxScope.RoadAlerts(
    road: RoadState,
    warnM: Int,
    onNotABump: (Long) -> Unit = {},
    onUndo: (Long) -> Unit = {},
    onSnooze: () -> Unit = {},
    onStop: () -> Unit = {},
    onTakeMe: (RestStop) -> Unit = {},
) {
    Column(
        Modifier.align(Alignment.TopCenter).padding(top = 96.dp),
        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        road.nextCamera?.let { CameraCard(it, warnM) }
        road.nextBump?.let { BumpCard(it) { onNotABump(it.hazard.id) } }
    }
    road.fatigue?.let { FatigueCard(it, onSnooze = onSnooze, onStop = onStop, onTakeMe = onTakeMe, modifier = Modifier.align(Alignment.Center)) }
    road.justAddedCameraId?.let { id -> SavedToast(Modifier.align(Alignment.BottomCenter).padding(bottom = 28.dp)) { onUndo(id) } }
}

/** "رادار بعد 350 م": red limit sign, distance, a bar that fills as the camera nears, and where it came from. */
@Composable
fun CameraCard(ahead: HazardAhead, warnM: Int, modifier: Modifier = Modifier) {
    val c = Hub.colors
    val h = ahead.hazard
    HubGlass(modifier.width(680.dp).testTag("road_camera"), hot = c.hot, radius = 30.dp) {
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 30.dp, vertical = 22.dp),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(26.dp),
        ) {
            if (h.limitKmh != null) LimitSign(h.limitKmh!!, 112.dp) else CameraGlyph(112.dp)
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                DistanceTitle(stringResource(R.string.hub_road_camera_in), ahead.distanceM)
                ProgressToward(ahead.distanceM, warnM, Brush.horizontalGradient(listOf(Color(0xFFFFB020), c.hot)))
                Text(
                    stringResource(if (h.source == HazardSource.USER) R.string.hub_road_camera_user else R.string.hub_road_camera_osm),
                    style = Hub.type.label, color = c.label,
                )
            }
        }
    }
}

/** "مطب بعد 120 م", learned from N drives, with «مش مطب». */
@Composable
fun BumpCard(ahead: HazardAhead, modifier: Modifier = Modifier, onNotABump: () -> Unit) {
    val c = Hub.colors
    HubGlass(modifier.width(620.dp).testTag("road_bump"), hot = Amber, radius = 30.dp) {
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 28.dp, vertical = 18.dp),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(22.dp),
        ) {
            WarningTriangle(84.dp)
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                DistanceTitle(stringResource(R.string.hub_road_bump_in), ahead.distanceM)
                Text(
                    if (ahead.hazard.source == HazardSource.OSM) stringResource(R.string.hub_road_bump_osm)
                    else stringResource(R.string.hub_road_bump_learned, localDigits(ahead.hazard.confirmations.toString())),
                    style = Hub.type.label, color = c.label,
                )
            }
            SmallGlassButton(stringResource(R.string.hub_road_not_bump), "road_not_bump", onNotABump)
        }
    }
}

/** Rest alert (mockup 10): hours driven, why, the nearest place to stop, and the two answers. */
@Composable
fun FatigueCard(
    alert: FatigueAlert,
    onSnooze: () -> Unit,
    onStop: () -> Unit,
    onTakeMe: (RestStop) -> Unit,
    modifier: Modifier = Modifier,
) {
    val c = Hub.colors
    Column(modifier.testTag("road_fatigue"), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(22.dp)) {
        HubGlass(Modifier.width(800.dp), hot = Amber, radius = 34.dp) {
            Column(
                Modifier.fillMaxWidth().padding(horizontal = 40.dp, vertical = 28.dp),
                horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                HubIcon(HubIcons.Timer, tint = Amber, size = 84.dp)
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                    Text(stringResource(R.string.hub_road_rest_driving), style = Hub.type.title, color = c.textStrong)
                    Text(
                        localDigits(String.format(Locale.US, "%d:%02d", alert.drivingMinutes / 60, alert.drivingMinutes % 60)),
                        style = Hub.type.number.copy(fontSize = 56.sp).numerals(), modifier = Modifier.tightLine(60.dp),
                    )
                    Text(stringResource(R.string.hub_road_rest_hours), style = Hub.type.title, color = c.textStrong)
                }
                Text(
                    stringResource(if (alert.reason == FatigueReason.NIGHT_DRIVE) R.string.hub_road_rest_night else R.string.hub_road_rest_long),
                    style = Hub.type.body, color = c.subtle, textAlign = TextAlign.Center,
                )
                alert.restStop?.let { stop ->
                    Row(
                        Modifier.padding(top = 6.dp).fillMaxWidth().clip(RoundedCornerShape(24.dp))
                            .background(c.ink.copy(alpha = 0.06f)).padding(horizontal = 22.dp, vertical = 14.dp)
                            .testTag("road_rest_stop"),
                        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp),
                    ) {
                        HubIcon(HubIcons.Pin, tint = Amber, size = 44.dp)
                        Column(Modifier.weight(1f)) {
                            Text(
                                (stop.name ?: stringResource(restKindLabel(stop.kind))) + " · " +
                                    stringResource(R.string.hub_road_km_away, localDigits(kmText(stop.distanceM))),
                                style = Hub.type.body, color = c.textStrong, maxLines = 1,
                            )
                            Text(stringResource(restKindLabel(stop.kind)), style = Hub.type.label, color = c.label)
                        }
                        SmallGlassButton(stringResource(R.string.hub_road_take_me), "road_take_me") { onTakeMe(stop) }
                    }
                }
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(18.dp)) {
            HubPrimaryButton(onStop, Amber, Modifier.width(300.dp).height(68.dp).testTag("road_rest_stop_now"), radius = 22.dp) {
                Text(stringResource(R.string.hub_road_rest_stop_now), style = Hub.type.heading, color = Color.White)
            }
            HubGlass(Modifier.width(300.dp).height(68.dp).testTag("road_rest_snooze"), onClick = onSnooze, radius = 22.dp, contentAlignment = Alignment.Center) {
                Text(stringResource(R.string.hub_road_rest_snooze), style = Hub.type.heading, color = c.textStrong)
            }
        }
    }
}

/** "اتحفظ الرادار" for 5 s with «تراجع». */
@Composable
fun SavedToast(modifier: Modifier = Modifier, onUndo: () -> Unit) {
    val c = Hub.colors
    HubGlass(modifier.testTag("road_saved"), radius = 30.dp) {
        Row(
            Modifier.padding(start = 26.dp, end = 10.dp, top = 10.dp, bottom = 10.dp),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(18.dp),
        ) {
            HubIcon(HubIcons.Pin, tint = c.go, size = 26.dp)
            Text(stringResource(R.string.hub_road_saved), style = Hub.type.body, color = c.textStrong)
            SmallGlassButton(stringResource(R.string.hub_road_undo), "road_undo", onUndo)
        }
    }
}

/**
 * The pin that saves a camera where the car is (agreed with Amr: one touch on our floating bar). The car says
 * «اتحفظ الرادار» and shows the 5 s undo toast; without GPS it says so instead.
 *
 * Car test 4: the old 48 dp circle needed several taps and gave no sign it had been touched. Now it is a bigger
 * target ([height], [width]) that lights up the moment a finger lands, before the save even starts.
 */
@Composable
fun RadarPinButton(modifier: Modifier = Modifier, height: Dp = 64.dp, width: Dp = height) {
    val scope = rememberCoroutineScope()
    val label = stringResource(R.string.hub_road_add_camera)
    var lit by remember { mutableStateOf(false) }
    var noFix by remember { mutableStateOf(false) }
    LaunchedEffect(lit) { if (lit) { delay(PIN_FLASH_MS); lit = false } }
    LaunchedEffect(noFix) { if (noFix) { delay(PIN_NO_FIX_MS); noFix = false } }
    val c = Hub.colors
    val shape = RoundedCornerShape(height * 0.32f)
    Box(modifier, contentAlignment = Alignment.Center) {
        Box(
            Modifier.size(width, height).clip(shape)
                .background(if (lit) c.hot.copy(alpha = 0.55f) else c.ink.copy(alpha = 0.09f))
                .border(2.dp, c.hot.copy(alpha = if (lit || noFix) 0.9f else 0.35f), shape)
                .hubClickable {
                    lit = true
                    scope.launch { noFix = HubServices.road.addCameraHere() == null }
                }
                .testTag("road_pin")
                .semantics { contentDescription = label },
            contentAlignment = Alignment.Center,
        ) { CameraGlyph(minOf(width, height) * 0.66f, tint = if (lit) Color.White else c.hot) }
        // No GPS: say so right on the pin instead of silently doing nothing.
        if (noFix) {
            Text(
                stringResource(R.string.hub_road_pin_no_fix), style = Hub.type.label.copy(fontWeight = FontWeight.Bold),
                color = Color.White, maxLines = 1,
                modifier = Modifier.clip(RoundedCornerShape(12.dp)).background(c.hot).padding(horizontal = 10.dp, vertical = 4.dp)
                    .testTag("road_pin_no_fix"),
            )
        }
    }
}

private const val PIN_FLASH_MS = 700L
private const val PIN_NO_FIX_MS = 2_500L

/** Round European-style limit sign: red ring, white face, black number. */
@Composable
fun LimitSign(kmh: Int, size: Dp, modifier: Modifier = Modifier) {
    Box(
        modifier.size(size).clip(CircleShape).background(Color(0xFFE5484D)).padding(size * 0.11f)
            .clip(CircleShape).background(Color.White).testTag("road_limit_sign"),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            localDigits(kmh.toString()), color = Color(0xFF111111),
            style = Hub.type.heading.copy(fontSize = (size.value * if (kmh >= 100) 0.30f else 0.36f).sp, fontWeight = FontWeight.Black),
            modifier = Modifier.tightLine(size * 0.42f),
        )
    }
}

@Composable
private fun DistanceTitle(prefix: String, distanceM: Int) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        Text(prefix, style = Hub.type.title, color = Hub.colors.textStrong)
        Text(localDigits(RoadPhrases.roundM(distanceM).toString()), style = Hub.type.number.copy(fontSize = 50.sp).numerals(), modifier = Modifier.tightLine(54.dp))
        Text(stringResource(R.string.hub_road_m), style = Hub.type.title, color = Hub.colors.textStrong)
    }
}

@Composable
private fun ProgressToward(distanceM: Int, warnM: Int, brush: Brush) {
    val done = (1f - distanceM.toFloat() / warnM.coerceAtLeast(1)).coerceIn(0.04f, 1f)
    Box(Modifier.fillMaxWidth().height(10.dp).clip(RoundedCornerShape(5.dp)).background(Hub.colors.ink.copy(alpha = 0.08f))) {
        Box(Modifier.fillMaxWidth(done).height(10.dp).clip(RoundedCornerShape(5.dp)).background(brush))
    }
}

@Composable
private fun SmallGlassButton(text: String, tag: String, onClick: () -> Unit) {
    Box(
        Modifier.widthIn(min = 120.dp).height(60.dp).clip(RoundedCornerShape(30.dp)).background(Hub.colors.ink.copy(alpha = 0.10f))
            .hubClickable(onClick = onClick).padding(horizontal = 22.dp).testTag(tag),
        contentAlignment = Alignment.Center,
    ) { Text(text, style = Hub.type.body.copy(fontWeight = FontWeight.Bold), color = Hub.colors.textStrong) }
}

/** A speed camera, drawn (no emoji on the car screen): body, lens and mount. */
@Composable
fun CameraGlyph(size: Dp, modifier: Modifier = Modifier, tint: Color = Hub.colors.textStrong) {
    Canvas(modifier.size(size).testTag("road_camera_glyph")) {
        val w = this.size.width
        val stroke = Stroke(w * 0.075f, cap = StrokeCap.Round)
        drawRoundRect(tint, Offset(w * 0.12f, w * 0.26f), Size(w * 0.62f, w * 0.36f),
            CornerRadius(w * 0.08f), style = stroke)
        drawCircle(tint, w * 0.09f, Offset(w * 0.43f, w * 0.44f), style = stroke)
        val flash = Path().apply { moveTo(w * 0.74f, w * 0.36f); lineTo(w * 0.9f, w * 0.28f); lineTo(w * 0.9f, w * 0.6f); lineTo(w * 0.74f, w * 0.52f) }
        drawPath(flash, tint, style = stroke)
        drawLine(tint, Offset(w * 0.43f, w * 0.62f), Offset(w * 0.43f, w * 0.86f), w * 0.075f, StrokeCap.Round)
        drawLine(tint, Offset(w * 0.28f, w * 0.86f), Offset(w * 0.58f, w * 0.86f), w * 0.075f, StrokeCap.Round)
    }
}

/** Amber warning triangle with "!". */
@Composable
private fun WarningTriangle(size: Dp) {
    Canvas(Modifier.size(size)) {
        val w = this.size.width
        val tri = Path().apply { moveTo(w / 2, w * 0.08f); lineTo(w * 0.96f, w * 0.88f); lineTo(w * 0.04f, w * 0.88f); close() }
        drawPath(tri, Amber)
        drawLine(Color(0xFF1A1200), Offset(w / 2, w * 0.36f), Offset(w / 2, w * 0.62f), w * 0.09f, StrokeCap.Round)
        drawCircle(Color(0xFF1A1200), w * 0.055f, Offset(w / 2, w * 0.75f))
    }
}

private fun restKindLabel(kind: RestStopKind) = when (kind) {
    RestStopKind.REST_AREA -> R.string.hub_road_rest_area
    RestStopKind.CAFE -> R.string.hub_road_rest_cafe
    RestStopKind.FUEL -> R.string.hub_road_rest_fuel
}

/** 6400 m → "6.4", 12 000 → "12". */
private fun kmText(m: Int): String = if (m < 10_000) "%.1f".format(Locale.US, m / 1000f) else (m / 1000).toString()

/** Google Maps turn-by-turn to the rest stop; Android Auto shows it on the car. */
private fun navigateTo(ctx: Context, lat: Double, lon: Double) {
    val uri = Uri.parse("google.navigation:q=%.6f,%.6f".format(Locale.US, lat, lon))
    runCatching {
        ctx.startActivity(Intent(Intent.ACTION_VIEW, uri).setPackage("com.google.android.apps.maps").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }.onFailure { Log.w("HubRoad", "navigate: ${it.message}") }
}
