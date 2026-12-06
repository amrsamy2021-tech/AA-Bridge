package dev.caraalink.hub.ui.travel

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.imageResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.caraalink.R
import dev.caraalink.hub.travel.GeoPoint
import dev.caraalink.hub.travel.LoadState
import dev.caraalink.hub.travel.RouteKind
import dev.caraalink.hub.travel.RouteMath
import dev.caraalink.hub.travel.StopKind
import dev.caraalink.hub.travel.TravelView
import dev.caraalink.hub.ui.LocalHubClock
import dev.caraalink.hub.ui.theme.Hub
import dev.caraalink.hub.ui.theme.HubGlass
import dev.caraalink.hub.ui.theme.HubIcon
import dev.caraalink.hub.ui.theme.HubIcons
import dev.caraalink.hub.ui.theme.HubPrimaryButton
import dev.caraalink.hub.ui.theme.HubThemes
import dev.caraalink.hub.ui.theme.clayRes
import dev.caraalink.hub.ui.trips.streetMap
import dev.caraalink.hub.ui.trips.glowRoute

/**
 * The trip on a drawn map (no tiles, phone-only): the route glowing from start to destination, the car on it,
 * cameras as red limit discs, and clay markers on the suggested fuel and rest stops.
 */
@Composable
internal fun TravelMap(v: TravelView, onPick: () -> Unit, modifier: Modifier = Modifier) {
    val c = Hub.colors
    val route = v.route
    val fuelArt = clayBitmap("fuel")
    val restArt = clayBitmap("timer")
    val flagArt = clayBitmap("flag")
    val text = rememberTextMeasurer()
    val fit = remember(route) { route?.let { RouteFit.of(RouteMath.sample(it, (it.geometryM / 240).coerceAtLeast(500.0))) } }
    Box(modifier) {
        Canvas(Modifier.fillMaxSize().testTag("travel_route")) {
            streetMap(c.map)
            if (route == null || fit == null) return@Canvas
            val pad = 56.dp.toPx()
            fun xy(p: GeoPoint) = fit.xy(p, size.width, size.height, pad)
            glowRoute(fit.points.map { xy(it) }, c.accent2, c.accent1, hole = c.map.base)
            val marker = 50.dp.toPx()
            flagArt?.let { clay(it, xy(route.end), marker) }
            // Cameras ahead: red disc with the limit when known.
            v.stops.filter { it.kind == StopKind.CAMERA && it.alongM > v.hereM }.take(MAX_CAMERAS).forEach { s ->
                val o = xy(s.point).let { Offset(it.first, it.second) }
                val r = 13.dp.toPx()
                drawCircle(Color.White, r + 2.dp.toPx(), o)
                drawCircle(CAMERA_RED, r, o)
                s.limitKmh?.let { limit ->
                    val layout = text.measure(limit.toString(), TextStyle(color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center))
                    drawText(layout, topLeft = Offset(o.x - layout.size.width / 2f, o.y - layout.size.height / 2f))
                }
            }
            v.fuel?.let { a -> fuelArt?.let { clay(it, xy(a.stop.point), marker) } }
            v.rest?.let { a -> restArt?.let { clay(it, xy(a.stop.point), marker) } }
            // The car: glowing dot where it is on the route.
            val car = xy(RouteMath.pointAt(route, v.hereM * route.geometryM / route.lengthM)).let { Offset(it.first, it.second) }
            drawCircle(c.accent1.copy(alpha = 0.25f), 20.dp.toPx(), car)
            drawCircle(Color.White, 9.dp.toPx(), car)
            drawCircle(c.accent1, 6.dp.toPx(), car)
        }
        when {
            v.mapsOnly -> Column(Modifier.align(Alignment.Center).padding(32.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Text(stringResource(R.string.hub_tr_maps_only), style = Hub.type.body, color = c.text, textAlign = TextAlign.Center)
                HubPrimaryButton(onClick = onPick, color = HubThemes.TileTrips, modifier = Modifier.padding(top = 18.dp).height(64.dp).testTag("travel_pick")) {
                    HubIcon(HubIcons.Pin, tint = Color.White, size = 24.dp)
                    Text("  " + stringResource(R.string.hub_tr_pick), style = Hub.type.body, color = Color.White)
                }
            }
            route == null && v.routeState == LoadState.LOADING ->
                Text(stringResource(R.string.hub_tr_routing), style = Hub.type.body, color = c.label, modifier = Modifier.align(Alignment.Center))
        }
        if (route?.kind == RouteKind.STRAIGHT) Chip(stringResource(R.string.hub_tr_estimate), Modifier.align(Alignment.TopStart))
        v.arrivalMs?.let { ms ->
            val clock = LocalHubClock.current
            Chip(stringResource(R.string.hub_tr_arrive, TravelFormat.clock(ms, clock.zone)), Modifier.align(Alignment.BottomEnd).testTag("travel_arrival"), HubIcons.Flag)
        } ?: v.navEta?.let { Chip(stringResource(R.string.hub_tr_arrive, it), Modifier.align(Alignment.BottomEnd), HubIcons.Flag) }
    }
}

@Composable
private fun Chip(text: String, modifier: Modifier, icon: ImageVector? = null) {
    HubGlass(modifier.padding(16.dp), radius = 50.dp) {
        Row(Modifier.padding(horizontal = 18.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
            icon?.let { HubIcon(it, tint = Hub.colors.accent1, size = 18.dp) }
            Text((if (icon != null) "  " else "") + text, style = Hub.type.label, color = Hub.colors.textStrong)
        }
    }
}

@Composable
private fun clayBitmap(name: String): ImageBitmap? {
    val ctx = LocalContext.current
    val res = remember(name) { clayRes(ctx, name) }
    return if (res == 0) null else ImageBitmap.imageResource(res)
}

/** [art] standing on [at], [px] square (its bottom a little below the point). */
private fun DrawScope.clay(art: ImageBitmap, at: Pair<Float, Float>, px: Float) {
    drawImage(
        art, dstOffset = IntOffset((at.first - px / 2).toInt(), (at.second - px * 0.92f).toInt()),
        dstSize = IntSize(px.toInt(), px.toInt()), filterQuality = FilterQuality.High,
    )
}

private const val MAX_CAMERAS = 8
private val CAMERA_RED = Color(0xFFE5484D)
