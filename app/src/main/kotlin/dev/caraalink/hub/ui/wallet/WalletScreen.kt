package dev.caraalink.hub.ui.wallet

import androidx.compose.foundation.Canvas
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
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import dev.caraalink.R
import dev.caraalink.hub.core.CarDocument
import dev.caraalink.hub.core.HubNavigator
import dev.caraalink.hub.core.HubScreen
import dev.caraalink.hub.core.HubServices
import dev.caraalink.hub.core.MaintItem
import dev.caraalink.hub.ui.LocalHubClock
import dev.caraalink.hub.ui.fuel.Refuel
import dev.caraalink.hub.ui.maint.MaintColors
import dev.caraalink.hub.ui.maint.MaintStatus
import dev.caraalink.hub.ui.maint.maintArtName
import dev.caraalink.hub.ui.theme.Hub
import dev.caraalink.hub.ui.theme.HubDimens
import dev.caraalink.hub.ui.theme.HubGlass
import dev.caraalink.hub.ui.theme.HubIcons
import dev.caraalink.hub.ui.theme.HubPrimaryButton
import dev.caraalink.hub.ui.theme.Pill
import dev.caraalink.hub.ui.theme.localDigits
import dev.caraalink.hub.ui.theme.tightLine
import dev.caraalink.hub.ui.trips.BigValue
import dev.caraalink.hub.ui.trips.ClayTile
import dev.caraalink.hub.ui.trips.ScreenHeader
import dev.caraalink.hub.ui.trips.grouped
import dev.caraalink.hub.wallet.DocReminder
import dev.caraalink.hub.wallet.WalletMath
import java.time.LocalDate
import java.time.YearMonth

/** Amber of the cost card and the "+ مصروف" button (FEATURES-v3 mockup 04). */
internal val WalletAmber = Color(0xFFF59E0B)

/**
 * Car wallet (FEATURES-v3 F5): the real cost per km this month, where the money went, the last entries, and the
 * papers and services that are due next. "+ مصروف" adds an expense right from the car.
 */
@Composable
fun WalletScreen(nav: HubNavigator) {
    val clock = LocalHubClock.current
    val fills by HubServices.fuel.fills.collectAsState(initial = emptyList())
    val trips by HubServices.trips.trips.collectAsState(initial = emptyList())
    val expenses by HubServices.expenses.expenses.collectAsState(initial = emptyList())
    val documents by HubServices.documents.documents.collectAsState(initial = emptyList())
    val maint by HubServices.maint.items.collectAsState(initial = emptyList())
    var monthsBack by remember { mutableIntStateOf(0) }
    var adding by remember { mutableStateOf(false) }
    val month = YearMonth.now(clock).minusMonths(monthsBack.toLong())
    val data = WalletMath.month(month, clock.zone, fills, expenses, trips)
    val recent = WalletMath.recent(fills, expenses)
    val due = dueItems(documents, maint, Refuel.odometerKm(fills, trips), LocalDate.now(clock), clock.millis())

    Box(Modifier.fillMaxSize().testTag("hub_wallet")) {
        Column(Modifier.fillMaxSize().padding(HubDimens.ScreenPadding)) {
            ScreenHeader(stringResource(R.string.hub_title_wallet), onBack = { nav.back() }) {
                Pill(Modifier.testTag("wallet_month"), accent = WalletAmber, onClick = { monthsBack = 1 - monthsBack }) {
                    Text(
                        stringResource(if (monthsBack == 0) R.string.hub_wallet_this_month else R.string.hub_wallet_last_month) +
                            " · " + monthName(month),
                        style = Hub.type.label, color = Hub.colors.textStrong,
                    )
                }
            }
            Row(Modifier.fillMaxWidth().height(250.dp).padding(top = 16.dp), horizontalArrangement = Arrangement.spacedBy(HubDimens.Gap)) {
                CostCard(data, Modifier.weight(1f).fillMaxHeight())
                SpendCard(data, Modifier.weight(1f).fillMaxHeight())
                RecentCard(recent, Modifier.weight(1f).fillMaxHeight())
            }
            Text(
                stringResource(R.string.hub_wallet_papers), style = Hub.type.label, color = Hub.colors.label,
                modifier = Modifier.padding(top = 14.dp, bottom = 8.dp),
            )
            Row(Modifier.fillMaxWidth().weight(1f), horizontalArrangement = Arrangement.spacedBy(HubDimens.Gap)) {
                if (due.isEmpty()) {
                    HubGlass(Modifier.fillMaxSize().testTag("wallet_papers_empty"), contentAlignment = Alignment.Center) {
                        Text(stringResource(R.string.hub_wallet_papers_empty), style = Hub.type.body, color = Hub.colors.label)
                    }
                } else {
                    due.take(4).forEach { DueCard(it, Modifier.weight(1f).fillMaxHeight()) }
                    repeat(4 - due.size.coerceAtMost(4)) { Spacer(Modifier.weight(1f)) }
                }
            }
            Row(Modifier.fillMaxWidth().height(72.dp).padding(top = 14.dp), horizontalArrangement = Arrangement.spacedBy(HubDimens.Gap)) {
                HubPrimaryButton(
                    onClick = { adding = true }, color = WalletAmber, radius = 22.dp,
                    modifier = Modifier.weight(1f).fillMaxHeight().testTag("wallet_add"),
                ) {
                    Text(stringResource(R.string.hub_wallet_add), style = Hub.type.heading, color = Color.White, modifier = Modifier.tightLine(34.dp))
                }
                HubGlass(
                    Modifier.weight(1f).fillMaxHeight().testTag("wallet_report"), onClick = { nav.go(HubScreen.REPORT) },
                    radius = 22.dp, contentAlignment = Alignment.Center,
                ) {
                    Text(stringResource(R.string.hub_wallet_report), style = Hub.type.heading, color = Hub.colors.textStrong)
                }
            }
        }
        if (adding) ExpenseSheet(onClose = { adding = false })
    }
}

@Composable
private fun CostCard(data: WalletMath.Month, modifier: Modifier) {
    val c = Hub.colors
    HubGlass(modifier.testTag("wallet_cost"), hot = WalletAmber) {
        Column(Modifier.fillMaxSize().padding(horizontal = 26.dp, vertical = 22.dp)) {
            Text(stringResource(R.string.hub_wallet_cost_km), style = Hub.type.label, color = c.subtle)
            Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.CenterStart) {
                val perKm = data.costPerKm
                if (perKm != null) {
                    BigValue(twoDecimals(perKm), stringResource(R.string.hub_wallet_cost_unit), size = 96, modifier = Modifier.testTag("wallet_cost_value"))
                } else {
                    Text(stringResource(R.string.hub_wallet_cost_none), style = Hub.type.body, color = c.label)
                }
            }
            Text(
                stringResource(R.string.hub_wallet_cost_line, monthName(data.month), grouped(data.km)),
                style = Hub.type.caption, color = c.label, maxLines = 1, overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun SpendCard(data: WalletMath.Month, modifier: Modifier) {
    val c = Hub.colors
    HubGlass(modifier.testTag("wallet_spend")) {
        Column(Modifier.fillMaxSize().padding(horizontal = 24.dp, vertical = 20.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(stringResource(R.string.hub_wallet_month_spend), style = Hub.type.label, color = c.subtle, modifier = Modifier.weight(1f))
                BigValue(grouped(data.total), stringResource(R.string.hub_wallet_egp), size = 32)
            }
            val max = data.byBucket.maxOfOrNull { it.second } ?: 0f
            data.byBucket.take(5).forEach { (bucket, egp) ->
                Row(Modifier.fillMaxWidth().height(26.dp).testTag("wallet_bar_${bucket.name.lowercase()}"), verticalAlignment = Alignment.CenterVertically) {
                    Text(bucket.label(), style = Hub.type.label, color = c.text, modifier = Modifier.width(96.dp), maxLines = 1)
                    Bar(if (max > 0f) egp / max else 0f, bucket.color(), Modifier.weight(1f).height(12.dp))
                    Text(grouped(egp), style = Hub.type.label.copy(fontWeight = FontWeight.Bold), color = c.textStrong,
                        modifier = Modifier.width(72.dp).padding(start = 12.dp), maxLines = 1)
                }
            }
        }
    }
}

/** A rounded bar that fills from the reading side, with a soft glow under the fill. */
@Composable
internal fun Bar(fraction: Float, color: Color, modifier: Modifier) {
    val track = Hub.colors.ink.copy(alpha = 0.07f)
    Canvas(modifier) {
        val r = CornerRadius(size.height / 2)
        drawRoundRect(track, cornerRadius = r)
        val w = (size.width * fraction.coerceIn(0f, 1f)).coerceAtLeast(size.height)
        val x = if (layoutDirection == LayoutDirection.Rtl) size.width - w else 0f
        drawRoundRect(color.copy(alpha = 0.22f), Offset(x - 3f, -3f), Size(w + 6f, size.height + 6f), CornerRadius(r.x + 3f))
        drawRoundRect(color, Offset(x, 0f), Size(w, size.height), r)
    }
}

@Composable
private fun RecentCard(recent: List<WalletMath.Entry>, modifier: Modifier) {
    val c = Hub.colors
    HubGlass(modifier.testTag("wallet_recent")) {
        Column(Modifier.fillMaxSize().padding(horizontal = 24.dp, vertical = 18.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(stringResource(R.string.hub_wallet_recent), style = Hub.type.label, color = c.subtle)
            if (recent.isEmpty()) Text(stringResource(R.string.hub_wallet_recent_empty), style = Hub.type.body, color = c.label)
            recent.forEach { e ->
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                    val (art, line) = e.bucket.art()
                    ClayTile(art, line, e.bucket.color().copy(alpha = 0.14f), size = 40.dp, radius = 12.dp)
                    val text = when {
                        e.liters != null -> stringResource(R.string.hub_wallet_fuel_line, oneDecimal(e.liters))
                        e.note != null -> e.bucket.label() + " · " + e.note
                        else -> e.bucket.label()
                    }
                    Text(text, style = Hub.type.body, color = c.text, modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(grouped(e.amountEgp), style = Hub.type.body.copy(fontWeight = FontWeight.Bold), color = c.textStrong)
                }
            }
        }
    }
}

/** A paper or a km-based service on the "due next" row. */
private sealed interface DueItem {
    val rank: Int
    data class Paper(val doc: CarDocument, val stage: DocReminder.Stage, val daysLeft: Long, val expires: LocalDate) : DueItem {
        override val rank: Int get() = if (stage == DocReminder.Stage.EXPIRED) 0 else if (stage == DocReminder.Stage.SOON) 1 else 2
    }
    data class Service(val item: MaintItem, val status: MaintStatus) : DueItem {
        override val rank: Int get() = when (status.level) {
            MaintStatus.Level.DUE -> 0
            MaintStatus.Level.WARN -> 1
            else -> 2
        }
    }
}

/**
 * Papers from the wallet and the km-based services from Maintenance (date-only maintenance items are papers
 * kept the old way and would show twice), most urgent first.
 */
private fun dueItems(docs: List<CarDocument>, maint: List<MaintItem>, odometer: Float?, today: LocalDate, nowMs: Long): List<DueItem> {
    val papers = docs.map {
        DueItem.Paper(it, DocReminder.stage(it, today), DocReminder.daysLeft(it, today), DocReminder.expiresOn(it))
    }
    val services = maint.filter { it.everyKm != null }.map { DueItem.Service(it, MaintStatus.of(it, odometer, nowMs)) }
        .filter { it.status.kmLeft != null }
    return (papers + services).sortedWith(
        compareBy<DueItem> { it.rank }.thenBy {
            when (it) {
                is DueItem.Paper -> it.daysLeft.toDouble()
                // ~50 km a day turns km into days, so papers and services interleave sensibly.
                is DueItem.Service -> (it.status.kmLeft ?: 0) / 50.0
            }
        },
    )
}

@Composable
private fun DueCard(item: DueItem, modifier: Modifier) {
    val c = Hub.colors
    val hot: Color? = when (item) {
        is DueItem.Paper -> when {
            item.stage == DocReminder.Stage.EXPIRED || item.daysLeft <= 10 -> MaintColors.Due
            item.stage == DocReminder.Stage.SOON -> WalletAmber
            else -> null
        }
        is DueItem.Service -> when (item.status.level) {
            MaintStatus.Level.DUE -> MaintColors.Due
            MaintStatus.Level.WARN -> WalletAmber
            else -> null
        }
    }
    val tag = when (item) {
        is DueItem.Paper -> "wallet_doc_${item.doc.id}"
        is DueItem.Service -> "wallet_service_${item.item.id}"
    }
    HubGlass(modifier.testTag(tag), hot = hot) {
        Column(Modifier.fillMaxSize().padding(horizontal = 24.dp, vertical = 18.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                val (art, line) = when (item) {
                    is DueItem.Paper -> item.doc.kind.art()
                    is DueItem.Service -> maintArtName(item.item) to HubIcons.Wrench
                }
                ClayTile(art, line, c.ink.copy(alpha = 0.05f), size = 50.dp, radius = 15.dp)
                Text(
                    when (item) {
                        is DueItem.Paper -> item.doc.title ?: item.doc.kind.label()
                        is DueItem.Service -> item.item.name
                    },
                    style = Hub.type.heading, color = c.textStrong, maxLines = 1, overflow = TextOverflow.Ellipsis,
                )
            }
            Spacer(Modifier.weight(1f))
            when (item) {
                is DueItem.Paper -> {
                    val left = item.daysLeft.coerceAtLeast(0)
                    BigValue(localDigits(left.toString()), stringResource(R.string.hub_wallet_days), size = 54, color = hot?.let { lighten(it) })
                    Text(
                        stringResource(
                            if (item.stage == DocReminder.Stage.EXPIRED) R.string.hub_wallet_expired else R.string.hub_wallet_expires_on,
                            dayMonth(item.expires),
                        ),
                        style = Hub.type.caption, color = c.label,
                    )
                }
                is DueItem.Service -> {
                    val left = item.status.kmLeft ?: 0
                    if (left > 0) {
                        BigValue(grouped(left.toFloat()), stringResource(R.string.hub_wallet_km), size = 54, color = hot?.let { lighten(it) })
                    } else {
                        Text(stringResource(R.string.hub_wallet_overdue), style = Hub.type.headline, color = MaintColors.Due)
                    }
                    Text(stringResource(R.string.hub_wallet_by_gps), style = Hub.type.caption, color = c.label)
                }
            }
        }
    }
}

private fun lighten(c: Color): Color = androidx.compose.ui.graphics.lerp(c, Color.White, 0.35f)
