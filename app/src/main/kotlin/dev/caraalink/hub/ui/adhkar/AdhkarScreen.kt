package dev.caraalink.hub.ui.adhkar

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import androidx.preference.PreferenceManager
import dev.caraalink.R
import dev.caraalink.hub.calc.Adhkar
import dev.caraalink.hub.core.HubNavigator
import dev.caraalink.hub.core.HubServices
import dev.caraalink.hub.ui.rememberHubNow
import dev.caraalink.hub.ui.theme.BackButton
import dev.caraalink.hub.ui.theme.Hub
import dev.caraalink.hub.ui.theme.HubGlass
import dev.caraalink.hub.ui.theme.HubIcon
import dev.caraalink.hub.ui.theme.HubIcons
import dev.caraalink.hub.ui.theme.Pill
import dev.caraalink.hub.ui.theme.localDigits
import dev.caraalink.hub.ui.theme.numerals
import dev.caraalink.hub.ui.theme.tightLine

/** Preference holding today's progress ("date|SESSION|index|said"), so a counter survives a replug. */
const val ADHKAR_PROGRESS_PREF = "hub_adhkar_progress"

/**
 * Morning / evening adhkar on the car (FEATURES-v3 F2). One dhikr at a time on a big glass card: tap the
 * card to count, it moves on by itself when the count is reached. Opened from Welcome and the Prayer screen.
 */
@Composable
fun AdhkarScreen(nav: HubNavigator) {
    val ctx = LocalContext.current
    val prefs = remember { PreferenceManager.getDefaultSharedPreferences(ctx) }
    val today by HubServices.prayer.today.collectAsState()
    val now = rememberHubNow()
    val c = Hub.colors

    // Outside both windows the screen still works: morning before noon, evening after.
    val session = Adhkar.sessionAt(now, today) ?: if (now.hour < 12) Adhkar.Session.MORNING else Adhkar.Session.EVENING
    val date = now.toLocalDate()
    var progress by remember(session, date) {
        mutableStateOf(Adhkar.decode(prefs.getString(ADHKAR_PROGRESS_PREF, null), date, session))
    }
    fun set(p: Adhkar.Progress) {
        progress = p
        prefs.edit().putString(ADHKAR_PROGRESS_PREF, Adhkar.encode(date, session, p)).apply()
    }
    val total = Adhkar.ITEMS.size

    Column(
        Modifier.fillMaxSize().padding(horizontal = 30.dp, vertical = 22.dp).testTag("hub_adhkar"),
        verticalArrangement = Arrangement.spacedBy(20.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(
                    stringResource(if (session == Adhkar.Session.MORNING) R.string.hub_adhkar_morning else R.string.hub_adhkar_evening),
                    style = Hub.type.title, color = c.textStrong,
                )
                Text(
                    localDigits(stringResource(R.string.hub_adhkar_of, (progress.index + 1).coerceAtMost(total).toString(), total.toString())),
                    style = Hub.type.label.copy(fontWeight = FontWeight.Normal), color = c.label, modifier = Modifier.testTag("adhkar_position"),
                )
            }
            if (Adhkar.isKahfTime(now, today)) {
                Pill(accent = c.warn) { Text(stringResource(R.string.hub_adhkar_kahf), style = Hub.type.label, color = c.textStrong) }
                Box(Modifier.size(16.dp))
            }
            BackButton({ nav.back() })
        }

        HubGlass(
            Modifier.fillMaxWidth().weight(1f).testTag("adhkar_card"),
            onClick = { set(progress.tap()) },
            hot = c.accent2,
            contentAlignment = Alignment.Center,
        ) {
            if (progress.done) {
                Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    HubIcon(HubIcons.Mosque, tint = c.accent2, size = 64.dp)
                    Text(stringResource(R.string.hub_adhkar_done), style = Hub.type.headline, color = c.textStrong, modifier = Modifier.testTag("adhkar_done"))
                }
            } else {
                val item = Adhkar.ITEMS[progress.index]
                Column(
                    Modifier.widthIn(max = 1080.dp).padding(horizontal = 40.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    Text(
                        item.text(session),
                        style = Hub.type.heading.copy(
                            fontSize = if (item.text(session).length > 120) 30.sp else 38.sp,
                            fontWeight = FontWeight.Bold, textAlign = TextAlign.Center, lineHeight = 1.5.em,
                        ),
                        color = c.textStrong, maxLines = 5, modifier = Modifier.testTag("adhkar_text"),
                    )
                    Text(
                        if (item.quran) stringResource(R.string.hub_adhkar_recite) else stringResource(R.string.hub_adhkar_tap),
                        style = Hub.type.label, color = c.label,
                    )
                }
            }
        }

        Row(Modifier.fillMaxWidth().height(96.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(18.dp)) {
            Pill(onClick = { set(progress.previous()) }, modifier = Modifier.testTag("adhkar_prev")) {
                Text(stringResource(R.string.hub_adhkar_prev), style = Hub.type.body, color = c.textStrong)
            }
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                ProgressBar(progress.fraction)
                if (!progress.done) {
                    val count = Adhkar.ITEMS[progress.index].count
                    Text(
                        if (count == 1) stringResource(R.string.hub_adhkar_once)
                        else localDigits(stringResource(R.string.hub_adhkar_times, count.toString())),
                        style = Hub.type.caption, color = c.label, modifier = Modifier.align(Alignment.CenterHorizontally),
                    )
                }
            }
            if (progress.done) {
                Pill(onClick = { set(Adhkar.Progress()) }, modifier = Modifier.testTag("adhkar_restart")) {
                    Text(stringResource(R.string.hub_adhkar_restart), style = Hub.type.body, color = c.textStrong)
                }
            } else {
                Counter(progress.said, Adhkar.ITEMS[progress.index].count)
                Pill(onClick = { set(progress.skip()) }, modifier = Modifier.testTag("adhkar_next")) {
                    Text(stringResource(R.string.hub_adhkar_next), style = Hub.type.body, color = c.textStrong)
                }
            }
        }
    }
}

/** Count ring: how many of [count] were said, the number big in the middle. */
@Composable
private fun Counter(said: Int, count: Int) {
    val c = Hub.colors
    Box(Modifier.size(92.dp).testTag("adhkar_counter"), contentAlignment = Alignment.Center) {
        Canvas(Modifier.fillMaxSize()) {
            val w = 7.dp.toPx()
            val arc = Size(size.width - w, size.height - w)
            val tl = Offset(w / 2, w / 2)
            drawArc(c.track, 0f, 360f, false, tl, arc, style = Stroke(w))
            drawArc(
                Brush.sweepGradient(listOf(c.accent1, c.accent2, c.accent1)), -90f, 360f * said / count.coerceAtLeast(1),
                false, tl, arc, style = Stroke(w, cap = StrokeCap.Round),
            )
        }
        Text(
            localDigits(said.toString()), style = Hub.type.number.copy(fontSize = 38.sp).numerals(),
            modifier = Modifier.tightLine(44.dp),
        )
    }
}

@Composable
private fun ProgressBar(fraction: Float) {
    val c = Hub.colors
    Box(Modifier.fillMaxWidth().height(10.dp).clip(RoundedCornerShape(5.dp)).background(c.track).testTag("adhkar_progress")) {
        Box(
            Modifier.fillMaxHeight().fillMaxWidth(fraction.coerceIn(0f, 1f))
                .background(Brush.horizontalGradient(listOf(c.accent1, c.accent2))),
        )
    }
}
