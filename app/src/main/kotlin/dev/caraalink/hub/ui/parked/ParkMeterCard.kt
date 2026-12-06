package dev.caraalink.hub.ui.parked

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.caraalink.R
import dev.caraalink.hub.calc.ParkMeter
import dev.caraalink.hub.ui.rememberHubNow
import dev.caraalink.hub.ui.theme.Hub
import dev.caraalink.hub.ui.theme.HubGlass
import dev.caraalink.hub.ui.theme.HubIcon
import dev.caraalink.hub.ui.theme.HubIcons
import dev.caraalink.hub.ui.theme.Pill
import dev.caraalink.hub.ui.theme.localDigits
import dev.caraalink.hub.ui.theme.numerals
import dev.caraalink.hub.ui.theme.tightLine

/** The ring is drawn against this much time: a full ring is two hours. */
private const val RING_FULL_MS = 120 * 60_000L

/**
 * Parking meter card on the Parked screen (FEATURES-v3 F4): time left in a ring, +30/+60/+120 buttons and stop.
 * The same meter runs on the phone notification, which also warns before the end.
 */
@Composable
fun ParkMeterCard(modifier: Modifier = Modifier) {
    val ctx = LocalContext.current
    val meter by remember { ParkMeterStore.meter(ctx) }.collectAsState()
    val nowMs = rememberHubNow().toInstant().toEpochMilli()
    val c = Hub.colors
    val left = meter.remainingMs(nowMs)
    val over = meter.expired(nowMs)
    val ringColor = if (over) c.hot else c.accent1

    HubGlass(modifier.testTag("parked_meter"), hot = if (meter.running) ringColor else null) {
        Column(
            Modifier.fillMaxSize().padding(22.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                HubIcon(HubIcons.Timer, tint = c.accent2, size = 36.dp)
                Text(stringResource(R.string.hub_meter_title), style = Hub.type.heading, color = c.textStrong)
            }
            if (left != null) {
                Box(Modifier.size(150.dp), contentAlignment = Alignment.Center) {
                    Canvas(Modifier.fillMaxSize()) {
                        val w = 11.dp.toPx()
                        val tl = Offset(w / 2, w / 2)
                        val arc = Size(size.width - w, size.height - w)
                        drawArc(c.track, 0f, 360f, false, tl, arc, style = Stroke(w))
                        val sweep = 360f * (left.toFloat() / RING_FULL_MS).coerceIn(0f, 1f)
                        drawArc(Brush.sweepGradient(listOf(ringColor, c.accent2, ringColor)), -90f, sweep, false, tl, arc,
                            style = Stroke(w, cap = StrokeCap.Round))
                    }
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(
                            localDigits(ParkMeter.format(left)), style = Hub.type.number.copy(fontSize = 44.sp).numerals(hot = over),
                            modifier = Modifier.tightLine(50.dp).testTag("parked_meter_left"),
                        )
                        Text(
                            stringResource(if (over) R.string.hub_meter_over else R.string.hub_meter_left),
                            style = Hub.type.caption.copy(fontWeight = FontWeight.SemiBold), color = if (over) c.hot else c.label,
                        )
                    }
                }
            } else {
                Text(stringResource(R.string.hub_meter_start_hint), style = Hub.type.body, color = c.label, modifier = Modifier.padding(vertical = 8.dp))
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally)) {
                ParkMeter.STEPS_MIN.forEach { min ->
                    Pill(onClick = { ParkMeterStore.add(ctx, min, nowMs) }, modifier = Modifier.testTag("parked_meter_add_$min")) {
                        Text(localDigits(stringResource(R.string.hub_meter_add, min.toString())), style = Hub.type.label, color = c.textStrong)
                    }
                }
            }
            if (meter.running) {
                Pill(accent = c.hot, onClick = { ParkMeterStore.stop(ctx) }, modifier = Modifier.testTag("parked_meter_stop")) {
                    Text(stringResource(R.string.hub_meter_stop), style = Hub.type.label, color = c.textStrong)
                }
            }
        }
    }
}
