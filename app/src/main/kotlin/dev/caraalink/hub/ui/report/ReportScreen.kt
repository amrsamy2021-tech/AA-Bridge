package dev.caraalink.hub.ui.report

import androidx.compose.foundation.Canvas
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
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.caraalink.R
import dev.caraalink.hub.core.HubNavigator
import dev.caraalink.hub.core.HubServices
import dev.caraalink.hub.report.Badge
import dev.caraalink.hub.report.BadgeKind
import dev.caraalink.hub.report.Challenge
import dev.caraalink.hub.report.DrivingScore
import dev.caraalink.hub.report.MonthReport
import dev.caraalink.hub.report.MonthReports
import dev.caraalink.hub.ui.LocalHubClock
import dev.caraalink.hub.ui.theme.Hub
import dev.caraalink.hub.ui.theme.HubDimens
import dev.caraalink.hub.ui.theme.HubGlass
import dev.caraalink.hub.ui.theme.HubIcons
import dev.caraalink.hub.ui.theme.HubPrimaryButton
import dev.caraalink.hub.ui.theme.localDigits
import dev.caraalink.hub.ui.theme.tightLine
import dev.caraalink.hub.ui.trips.BigValue
import dev.caraalink.hub.ui.trips.ClayTile
import dev.caraalink.hub.ui.trips.ScreenHeader
import dev.caraalink.hub.ui.trips.grouped
import dev.caraalink.hub.ui.trips.whole
import dev.caraalink.hub.ui.wallet.Bar
import dev.caraalink.hub.ui.wallet.monthName
import dev.caraalink.hub.ui.wallet.oneDecimal
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.YearMonth
import java.time.temporal.TemporalAdjusters

/** The report's green (FEATURES-v3 mockup 05). */
internal val ReportGreen = Color(0xFF22C55E)

/** Score colour: green when calm, amber when it needs care, red when rough. */
fun scoreColor(score: Int?): Color = when {
    score == null -> Color(0xFF64748B)
    score >= 75 -> ReportGreen
    score >= 60 -> Color(0xFFF59E0B)
    else -> Color(0xFFEF4444)
}

/**
 * Monthly report (FEATURES-v3 F6): driving score with its grade and the change from last month, the month's
 * numbers, badges and the weekly challenge. "الشهور اللي فاتت" steps back a month; "شارك" sends a picture to the
 * phone to share.
 */
@Composable
fun ReportScreen(nav: HubNavigator) {
    val clock = LocalHubClock.current
    val zone = clock.zone
    val today = LocalDate.now(clock)
    val trips by HubServices.trips.trips.collectAsState(initial = emptyList())
    val fills by HubServices.fuel.fills.collectAsState(initial = emptyList())
    val overall by HubServices.fuel.litersPer100.collectAsState(initial = null)
    val current = YearMonth.now(clock)
    val months = (listOf(current) + MonthReports.months(trips, zone)).distinct().sortedDescending()
    var index by remember { mutableIntStateOf(0) }
    val month = months[index.coerceIn(0, months.lastIndex)]
    val weekStart = today.with(TemporalAdjusters.previousOrSame(DayOfWeek.SATURDAY))
    val from = minOf(month.minusMonths(1).atDay(1), weekStart).atStartOfDay(zone).toInstant().toEpochMilli()
    val events by remember(from) { HubServices.driveEvents.since(from) }.collectAsState(initial = emptyList())
    val report = MonthReports.build(month, zone, trips, fills, events, overall)
    val challenge = MonthReports.weekChallenge(today, zone, trips, events)
    val ctx = LocalContext.current
    var shared by remember { mutableStateOf(false) }

    Column(Modifier.fillMaxSize().padding(HubDimens.ScreenPadding).testTag("hub_report")) {
        ScreenHeader(stringResource(R.string.hub_report_title, monthName(month)), onBack = { nav.back() })
        Row(Modifier.fillMaxWidth().weight(1f).padding(top = 16.dp), horizontalArrangement = Arrangement.spacedBy(HubDimens.Gap)) {
            ScoreCard(report, Modifier.width(400.dp).fillMaxHeight())
            Column(Modifier.weight(1f).fillMaxHeight(), verticalArrangement = Arrangement.spacedBy(HubDimens.Gap)) {
                Row(Modifier.weight(1f), horizontalArrangement = Arrangement.spacedBy(HubDimens.Gap)) {
                    Stat(stringResource(R.string.hub_report_km), grouped(report.km), stringResource(R.string.hub_wallet_km), "report_km")
                    Stat(stringResource(R.string.hub_report_hours), whole(report.drivingMin / 60f), stringResource(R.string.hub_report_hours_unit), "report_hours")
                    Stat(stringResource(R.string.hub_report_avg), report.avgKmh?.let { whole(it) } ?: "—", stringResource(R.string.hub_kmh_unit), "report_avg")
                }
                Row(Modifier.weight(1f), horizontalArrangement = Arrangement.spacedBy(HubDimens.Gap)) {
                    Stat(stringResource(R.string.hub_report_fuel), report.litersPer100?.let { oneDecimal(it) } ?: "—", stringResource(R.string.hub_report_fuel_unit), "report_fuel")
                    Stat(stringResource(R.string.hub_report_brakes), localDigits(report.hardBrakes.toString()), stringResource(R.string.hub_report_times), "report_brakes")
                    Stat(stringResource(R.string.hub_report_over), localDigits("${report.overLimitPercent.toInt()}%"), stringResource(R.string.hub_report_over_unit), "report_over")
                }
                BadgesCard(report.badges, challenge, Modifier.fillMaxWidth().height(200.dp))
            }
        }
        Row(Modifier.fillMaxWidth().height(72.dp).padding(top = 14.dp), horizontalArrangement = Arrangement.spacedBy(HubDimens.Gap)) {
            HubPrimaryButton(
                onClick = {
                    ReportShare.sendToPhone(ctx, report)
                    shared = true
                },
                color = Color(0xFF16A34A), radius = 22.dp, modifier = Modifier.weight(1f).fillMaxHeight().testTag("report_share"),
            ) {
                Text(stringResource(if (shared) R.string.hub_report_shared else R.string.hub_report_share), style = Hub.type.heading, color = Color.White, modifier = Modifier.tightLine(34.dp))
            }
            HubGlass(
                Modifier.weight(1f).fillMaxHeight().testTag("report_prev"), onClick = {
                    index = if (index >= months.lastIndex) 0 else index + 1
                    shared = false
                },
                radius = 22.dp, contentAlignment = Alignment.Center,
            ) {
                Text(stringResource(R.string.hub_report_prev), style = Hub.type.heading, color = Hub.colors.textStrong)
            }
        }
    }
}

@Composable
private fun ScoreCard(report: MonthReport, modifier: Modifier) {
    val c = Hub.colors
    val score = report.score?.score
    val color = scoreColor(score)
    HubGlass(modifier.testTag("report_score"), hot = color) {
        Column(Modifier.fillMaxSize().padding(24.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                ScoreRing(score, color, Modifier.size(260.dp))
                Text(
                    score?.let { localDigits(it.toString()) } ?: "—",
                    style = Hub.type.number.copy(fontSize = 96.sp, fontWeight = FontWeight.Light), color = c.textStrong,
                    modifier = Modifier.tightLine(104.dp).testTag("report_score_value"),
                )
            }
            Text(
                if (score != null) gradeLabel(DrivingScore.grade(score)) else stringResource(R.string.hub_report_no_score, grouped(DrivingScore.MIN_KM)),
                style = Hub.type.title.copy(fontSize = 30.sp), color = c.textStrong, textAlign = TextAlign.Center,
            )
            val prev = report.previousScore
            if (score != null && prev != null) {
                val last = monthName(report.month.minusMonths(1))
                val d = score - prev
                Text(
                    localDigits(
                        when {
                            d > 0 -> stringResource(R.string.hub_report_delta_up, d, last)
                            d < 0 -> stringResource(R.string.hub_report_delta_down, -d, last)
                            else -> stringResource(R.string.hub_report_delta_same, last)
                        },
                    ),
                    style = Hub.type.body, color = c.label, modifier = Modifier.padding(top = 6.dp),
                )
            }
        }
    }
}

/** The score ring: a dim track and a glowing arc from twelve o'clock, clockwise. */
@Composable
fun ScoreRing(score: Int?, color: Color, modifier: Modifier) {
    val track = Hub.colors.ink.copy(alpha = 0.07f)
    Canvas(modifier) {
        val w = 22.dp.toPx()
        val inset = w / 2 + 14.dp.toPx()
        val tl = Offset(inset, inset)
        val sz = Size(size.width - 2 * inset, size.height - 2 * inset)
        drawArc(track, 0f, 360f, false, tl, sz, style = Stroke(w))
        val sweep = 360f * ((score ?: 0) / 100f)
        if (sweep <= 0f) return@Canvas
        listOf(2.2f to 0.10f, 1.6f to 0.16f).forEach { (k, a) ->
            drawArc(color.copy(alpha = a), -90f, sweep, false, tl, sz, style = Stroke(w * k, cap = StrokeCap.Round))
        }
        drawArc(
            Brush.sweepGradient(listOf(color.copy(alpha = 0.75f), color, color)), -90f, sweep, false, tl, sz,
            style = Stroke(w, cap = StrokeCap.Round),
        )
    }
}

@Composable
fun gradeLabel(g: DrivingScore.Grade): String = stringResource(
    when (g) {
        DrivingScore.Grade.EXCELLENT -> R.string.hub_grade_excellent
        DrivingScore.Grade.CALM -> R.string.hub_grade_calm
        DrivingScore.Grade.CAREFUL -> R.string.hub_grade_careful
        DrivingScore.Grade.ROUGH -> R.string.hub_grade_rough
    },
)

@Composable
private fun androidx.compose.foundation.layout.RowScope.Stat(label: String, value: String, unit: String, tag: String) {
    HubGlass(Modifier.weight(1f).fillMaxHeight().testTag(tag)) {
        Column(Modifier.fillMaxSize().padding(horizontal = 24.dp, vertical = 18.dp)) {
            Text(label, style = Hub.type.label, color = Hub.colors.subtle)
            Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.CenterStart) {
                BigValue(value, unit, size = 50)
            }
        }
    }
}

fun BadgeKind.art(): Pair<String, ImageVector> = when (this) {
    BadgeKind.KM_1000 -> "flag" to HubIcons.Flag
    BadgeKind.NIGHT_DRIVER -> "moon" to HubIcons.Moon
    BadgeKind.SAVER -> "fuel" to HubIcons.Fuel
    BadgeKind.ROAD_TRIP -> "trips" to HubIcons.Route
    BadgeKind.SMOOTH -> "gauge" to HubIcons.Gauge
}

@Composable
fun BadgeKind.label(): String = stringResource(
    when (this) {
        BadgeKind.KM_1000 -> R.string.hub_badge_km_1000
        BadgeKind.NIGHT_DRIVER -> R.string.hub_badge_night
        BadgeKind.SAVER -> R.string.hub_badge_saver
        BadgeKind.ROAD_TRIP -> R.string.hub_badge_road_trip
        BadgeKind.SMOOTH -> R.string.hub_badge_smooth
    },
)

@Composable
private fun BadgesCard(badges: List<Badge>, challenge: Challenge, modifier: Modifier) {
    val c = Hub.colors
    HubGlass(modifier.testTag("report_badges")) {
        Column(Modifier.fillMaxSize().padding(horizontal = 24.dp, vertical = 16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(stringResource(R.string.hub_report_badges), style = Hub.type.label, color = c.subtle, modifier = Modifier.weight(1f))
                Text(
                    localDigits(stringResource(R.string.hub_report_challenge, challenge.goal, challenge.done.coerceAtMost(challenge.goal))),
                    style = Hub.type.caption, color = c.label,
                )
            }
            Row(Modifier.weight(1f).fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Row(Modifier.weight(1.3f), horizontalArrangement = Arrangement.SpaceEvenly) {
                    badges.forEach { b ->
                        Column(
                            Modifier.alpha(if (b.earned) 1f else 0.38f).testTag("badge_${b.kind.name.lowercase()}"),
                            horizontalAlignment = Alignment.CenterHorizontally,
                        ) {
                            val (art, line) = b.kind.art()
                            ClayTile(art, line, Color.Transparent, size = 62.dp, radius = 18.dp, art = 58.dp)
                            Text(b.kind.label(), style = Hub.type.caption.copy(fontWeight = FontWeight.Bold),
                                color = if (b.earned) c.textStrong else c.label)
                        }
                    }
                }
                Bar(challenge.done / challenge.goal.toFloat(), ReportGreen, Modifier.weight(1f).height(14.dp).padding(start = 18.dp).testTag("report_challenge"))
            }
        }
    }
}
