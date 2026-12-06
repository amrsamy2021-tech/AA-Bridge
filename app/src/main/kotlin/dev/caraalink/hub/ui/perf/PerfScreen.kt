package dev.caraalink.hub.ui.perf

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.caraalink.R
import dev.caraalink.hub.core.HubNavigator
import dev.caraalink.hub.core.HubServices
import dev.caraalink.hub.core.PerfKind
import dev.caraalink.hub.core.PerfRun
import dev.caraalink.hub.core.SpeedSample
import dev.caraalink.hub.ui.theme.Hub
import dev.caraalink.hub.ui.theme.HubDimens
import dev.caraalink.hub.ui.theme.HubGlass
import dev.caraalink.hub.ui.theme.Pill
import dev.caraalink.hub.ui.trips.BigValue
import dev.caraalink.hub.ui.trips.ScreenHeader
import dev.caraalink.hub.ui.trips.whole
import dev.caraalink.hub.ui.wallet.oneDecimal
import kotlin.math.ceil

private val PerfAmber = Color(0xFFF59E0B)
private val BestGrey = Color(0xFF9CA3AF)

/** Target speed line on the chart: the speed the run ends at. */
private fun PerfKind.target(): Float? = when (this) {
    PerfKind.ZERO_100 -> 100f
    PerfKind.MID_80_120 -> 120f
    PerfKind.QUARTER_MILE_400M -> null
    PerfKind.BRAKE_100_0 -> 0f
}

@Composable
private fun PerfKind.label(): String = stringResource(
    when (this) {
        PerfKind.ZERO_100 -> R.string.hub_perf_zero100
        PerfKind.MID_80_120 -> R.string.hub_perf_mid
        PerfKind.QUARTER_MILE_400M -> R.string.hub_perf_quarter
        PerfKind.BRAKE_100_0 -> R.string.hub_perf_brake
    },
)

@Composable
private fun PerfKind.unit(): String = stringResource(if (this == PerfKind.BRAKE_100_0) R.string.hub_perf_m else R.string.hub_perf_sec)

@Composable
private fun PerfKind.value(r: Float): String = if (this == PerfKind.BRAKE_100_0) whole(r) else oneDecimal(r)

/**
 * Performance (FEATURES-v3 F7): the runs the app measured by itself, best and latest, and the speed curve of the
 * latest run against the best one. Tap a run on the side to chart it.
 */
@Composable
fun PerfScreen(nav: HubNavigator) {
    val runs by HubServices.perfRuns.runs.collectAsState(initial = emptyList())
    var selected by remember { mutableStateOf(PerfKind.ZERO_100) }
    val byKind = runs.groupBy { it.kind }
    fun latest(k: PerfKind) = byKind[k]?.maxByOrNull { it.atMs }
    fun best(k: PerfKind) = byKind[k]?.minByOrNull { it.result }

    Column(Modifier.fillMaxSize().padding(HubDimens.ScreenPadding).testTag("hub_perf")) {
        ScreenHeader(stringResource(R.string.hub_title_perf), onBack = { nav.back() })
        Row(Modifier.fillMaxWidth().weight(1f).padding(top = 16.dp, bottom = 8.dp), horizontalArrangement = Arrangement.spacedBy(HubDimens.Gap)) {
            ChartCard(selected, latest(selected), best(selected), Modifier.weight(1f).fillMaxHeight())
            Column(Modifier.width(400.dp).fillMaxHeight(), verticalArrangement = Arrangement.spacedBy(HubDimens.Gap)) {
                val main = selected
                HeroCard(main, latest(main), best(main), Modifier.fillMaxWidth().weight(2f))
                PerfKind.entries.filter { it != main }.forEach { k ->
                    SmallCard(k, best(k), Modifier.fillMaxWidth().weight(1f)) { selected = k }
                }
            }
        }
    }
}

@Composable
private fun HeroCard(kind: PerfKind, latest: PerfRun?, best: PerfRun?, modifier: Modifier) {
    val c = Hub.colors
    HubGlass(modifier.testTag("perf_hero"), hot = PerfAmber) {
        Column(Modifier.fillMaxSize().padding(horizontal = 26.dp, vertical = 20.dp)) {
            Text(kind.label(), style = Hub.type.label, color = c.subtle)
            Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.CenterStart) {
                if (latest != null) BigValue(kind.value(latest.result), kind.unit(), size = 100, modifier = Modifier.testTag("perf_hero_value"))
                else Text(stringResource(R.string.hub_perf_no_run), style = Hub.type.heading, color = c.label)
            }
            Text(
                when {
                    best == null -> stringResource(R.string.hub_perf_none)
                    kind == PerfKind.BRAKE_100_0 -> stringResource(R.string.hub_perf_best_line_m, whole(best.result), whole(best.accuracy))
                    else -> stringResource(R.string.hub_perf_best_line, oneDecimal(best.result), oneDecimal(best.accuracy))
                },
                style = Hub.type.caption, color = c.label, maxLines = 2,
            )
        }
    }
}

@Composable
private fun SmallCard(kind: PerfKind, best: PerfRun?, modifier: Modifier, onClick: () -> Unit) {
    HubGlass(modifier.testTag("perf_${kind.name.lowercase()}"), onClick = onClick, radius = HubDimens.CardRadiusSmall) {
        Row(Modifier.fillMaxSize().padding(horizontal = 24.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(kind.label(), style = Hub.type.body, color = Hub.colors.subtle, modifier = Modifier.weight(1f), maxLines = 1)
            if (best != null) BigValue(kind.value(best.result), kind.unit(), size = 40)
            else Text("—", style = Hub.type.heading, color = Hub.colors.label)
        }
    }
}

@Composable
private fun ChartCard(kind: PerfKind, latest: PerfRun?, best: PerfRun?, modifier: Modifier) {
    HubGlass(modifier.testTag("perf_chart")) {
        Column(Modifier.fillMaxSize().padding(22.dp)) {
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Pill(accent = PerfAmber) { Text("━ " + stringResource(R.string.hub_perf_latest), style = Hub.type.label, color = PerfAmber) }
                if (best != null && best.id != latest?.id) {
                    Pill(accent = BestGrey) { Text("┅ " + stringResource(R.string.hub_perf_best), style = Hub.type.label, color = Hub.colors.text) }
                }
            }
            SpeedChart(kind, latest?.curve.orEmpty(), best?.takeIf { it.id != latest?.id }?.curve.orEmpty(), Modifier.weight(1f).fillMaxWidth().padding(top = 12.dp))
        }
    }
}

/**
 * Speed over time, always drawn left to right (time does not mirror in Arabic): a glowing amber line for the
 * latest run, a dashed grey one for the best, the target speed as a dotted line with a dot where the run hit it.
 */
@Composable
private fun SpeedChart(kind: PerfKind, latest: List<SpeedSample>, best: List<SpeedSample>, modifier: Modifier) {
    val measurer = rememberTextMeasurer()
    val labelStyle = TextStyle(color = Hub.colors.label, fontSize = 15.sp, fontFamily = Hub.type.caption.fontFamily, textAlign = TextAlign.Center)
    val all = latest + best
    val maxT = ((all.maxOfOrNull { it.tMs } ?: 12_000L) / 1000.0).let { ceil(it / 2) * 2 }.coerceAtLeast(2.0).toFloat()
    val maxV = ((all.maxOfOrNull { it.kmh } ?: 100f) / 20f).let { ceil(it) * 20 }.coerceAtLeast(20.0).toFloat()
    Canvas(modifier.testTag("perf_curve")) {
        val left = 56.dp.toPx()
        val bottom = size.height - 34.dp.toPx()
        val top = 10.dp.toPx()
        val right = size.width - 10.dp.toPx()
        fun x(tMs: Long) = left + (right - left) * (tMs / 1000f / maxT)
        fun y(v: Float) = bottom - (bottom - top) * (v / maxV)
        // Grid and axis labels.
        var v = 20f
        while (v <= maxV) {
            drawLine(Color.White.copy(alpha = 0.06f), Offset(left, y(v)), Offset(right, y(v)), 1.dp.toPx())
            label(measurer, labelStyle, v.toInt().toString(), Offset(left - 28.dp.toPx(), y(v)))
            v += 20f
        }
        val step = if (maxT > 16) 4 else 2
        var t = 0
        while (t <= maxT) {
            label(measurer, labelStyle, "${t}s", Offset(x(t * 1000L), bottom + 18.dp.toPx()))
            t += step
        }
        kind.target()?.takeIf { it > 0f }?.let { target ->
            drawLine(PerfAmber.copy(alpha = 0.6f), Offset(left, y(target)), Offset(right, y(target)), 1.5.dp.toPx(),
                pathEffect = PathEffect.dashPathEffect(floatArrayOf(8f, 8f)))
        }
        if (best.size >= 2) {
            drawPath(path(best, ::x, ::y), BestGrey.copy(alpha = 0.7f),
                style = Stroke(3.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round, pathEffect = PathEffect.dashPathEffect(floatArrayOf(14f, 10f))))
        }
        if (latest.size >= 2) {
            val p = path(latest, ::x, ::y)
            listOf(14.dp to 0.10f, 8.dp to 0.18f).forEach { (w, a) ->
                drawPath(p, PerfAmber.copy(alpha = a), style = Stroke(w.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
            }
            drawPath(p, PerfAmber, style = Stroke(4.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
            val end = latest.last()
            drawCircle(Color.White, 9.dp.toPx(), Offset(x(end.tMs), y(end.kmh)))
            drawCircle(PerfAmber, 9.dp.toPx(), Offset(x(end.tMs), y(end.kmh)), style = Stroke(3.dp.toPx()))
        }
    }
}

private fun path(pts: List<SpeedSample>, x: (Long) -> Float, y: (Float) -> Float): Path = Path().apply {
    moveTo(x(pts[0].tMs), y(pts[0].kmh))
    for (k in 1 until pts.size) lineTo(x(pts[k].tMs), y(pts[k].kmh))
}

private fun DrawScope.label(m: androidx.compose.ui.text.TextMeasurer, style: TextStyle, text: String, center: Offset) {
    val r = m.measure(text, style)
    drawText(r, topLeft = Offset(center.x - r.size.width / 2f, center.y - r.size.height / 2f))
}
