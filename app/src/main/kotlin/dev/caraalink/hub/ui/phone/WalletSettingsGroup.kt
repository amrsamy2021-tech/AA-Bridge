package dev.caraalink.hub.ui.phone

import android.app.DatePickerDialog
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.preference.PreferenceManager
import dev.caraalink.R
import dev.caraalink.hub.core.CarDocument
import dev.caraalink.hub.core.DocumentKind
import dev.caraalink.hub.core.Expense
import dev.caraalink.hub.core.ExpenseCategory
import dev.caraalink.hub.core.HubGraph
import dev.caraalink.hub.core.HubServices
import dev.caraalink.hub.core.HubSettings
import dev.caraalink.hub.report.MonthReports
import dev.caraalink.hub.ui.report.ReportShare
import dev.caraalink.hub.ui.wallet.label
import dev.caraalink.hub.wallet.DocReminder
import dev.caraalink.hub.wallet.DocReminders
import dev.caraalink.hub.wallet.WalletMath
import dev.caraalink.hub.wallet.WalletMath.Bucket
import dev.caraalink.ui.theme.Dash
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

/**
 * Phone side of the car wallet and the monthly report (FEATURES-v3 F5/F6): the car papers with their expiry dates
 * and reminders, this month's expenses (add, delete), sharing last month's report, and the wallet tile switch.
 * [liveData] needs the Hub's database; tests that only check the switch leave it off.
 */
@Composable
internal fun WalletSettingsGroup(liveData: Boolean) {
    val context = LocalContext.current
    val prefs = remember { PreferenceManager.getDefaultSharedPreferences(context) }
    var settings by remember { mutableStateOf(HubSettings.read(prefs)) }
    SectionTitle(stringResource(R.string.hub_ws6_settings))
    Group {
        SwitchRow(stringResource(R.string.hub_ws6_wallet_on), null, settings.walletOn, "hubset_wallet_on") { on ->
            prefs.edit().putBoolean(HubSettings.WALLET_ON, on).apply()
            settings = HubSettings.read(prefs)
        }
        Divider()
        Row(Modifier.fillMaxWidth().heightIn(min = 64.dp).padding(horizontal = 16.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(stringResource(R.string.hub_ws6_remind_default, settings.docRemindDays), color = Dash.Text, fontSize = 16.sp, modifier = Modifier.weight(1f))
            listOf(-7, 7).forEach { step ->
                Box(
                    Modifier.padding(start = 8.dp).size(44.dp).clip(CircleShape).background(Dash.Track)
                        .clickable {
                            prefs.edit().putInt(HubSettings.DOC_REMIND_DAYS, (settings.docRemindDays + step).coerceIn(0, 90)).apply()
                            settings = HubSettings.read(prefs)
                        }
                        .testTag(if (step < 0) "hubset_remind_minus" else "hubset_remind_plus"),
                    contentAlignment = Alignment.Center,
                ) { Text(if (step < 0) "−" else "+", color = Dash.Text, fontSize = 22.sp, fontWeight = FontWeight.Bold) }
            }
        }
    }
    if (!liveData) return
    val ready = remember { HubServices.installed || runCatching { HubGraph.install(context) }.isSuccess }
    if (!ready) return
    LaunchedEffectOnce { DocReminders.schedule(context) }
    Papers(settings.docRemindDays)
    Expenses()
}

@Composable
private fun LaunchedEffectOnce(block: () -> Unit) = androidx.compose.runtime.LaunchedEffect(Unit) { block() }

@Composable
private fun locale(): Locale = LocalConfiguration.current.locales[0] ?: Locale.getDefault()

@Composable
private fun Papers(defaultRemind: Int) {
    val context = LocalContext.current
    val docs by HubServices.documents.documents.collectAsState(initial = emptyList())
    var editing by remember { mutableStateOf<CarDocument?>(null) }
    val today = LocalDate.now()
    val fmt = DateTimeFormatter.ofPattern("d MMMM yyyy", locale())
    Group {
        Text(stringResource(R.string.hub_ws6_papers), color = Dash.Text, fontSize = 16.sp,
            modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 14.dp, bottom = 6.dp))
        docs.forEach { d ->
            val left = DocReminder.daysLeft(d, today)
            val color = when (DocReminder.stage(d, today)) {
                DocReminder.Stage.EXPIRED -> androidx.compose.ui.graphics.Color(0xFFEF4444)
                DocReminder.Stage.SOON -> androidx.compose.ui.graphics.Color(0xFFF59E0B)
                DocReminder.Stage.OK -> Dash.Teal
            }
            Row(
                Modifier.fillMaxWidth().clickable { editing = d }.padding(horizontal = 16.dp, vertical = 12.dp).testTag("hubset_doc_${d.id}"),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(Modifier.weight(1f)) {
                    Text(d.title ?: d.kind.label(), color = Dash.Text, fontSize = 16.sp, fontWeight = FontWeight.Bold)
                    Text(DocReminder.expiresOn(d).format(fmt), color = Dash.Text.copy(alpha = 0.7f), fontSize = 14.sp)
                }
                Text(stringResource(R.string.hub_papers_banner_days, left.coerceAtLeast(0).toString()), color = color, fontSize = 15.sp, fontWeight = FontWeight.Bold)
            }
            Divider()
        }
        TextButton(onClick = {
            editing = CarDocument(0, DocumentKind.INSURANCE, null, today.plusYears(1).toEpochDay(), defaultRemind)
        }, modifier = Modifier.padding(horizontal = 8.dp).testTag("hubset_doc_add")) {
            Text(stringResource(R.string.hub_ws6_add_paper), color = Dash.Teal, fontSize = 16.sp, fontWeight = FontWeight.Bold)
        }
    }
    editing?.let { doc ->
        val scope = rememberCoroutineScope()
        DocDialog(
            doc,
            onDismiss = { editing = null },
            onSave = { d -> scope.launch { HubServices.documents.upsert(d); DocReminders.checkNow(context) }; editing = null },
            onDelete = { id -> scope.launch { HubServices.documents.delete(id) }; editing = null },
        )
    }
}

@Composable
private fun DocDialog(initial: CarDocument, onDismiss: () -> Unit, onSave: (CarDocument) -> Unit, onDelete: (Long) -> Unit) {
    val context = LocalContext.current
    var doc by remember { mutableStateOf(initial) }
    val fmt = DateTimeFormatter.ofPattern("d MMMM yyyy", locale())
    Dialog(onDismissRequest = onDismiss) {
        Column(
            Modifier.clip(RoundedCornerShape(22.dp)).background(Dash.Tile).padding(18.dp).verticalScroll(rememberScrollState()).testTag("hubset_doc_dialog"),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Text(stringResource(R.string.hub_ws6_paper_kind), color = Dash.Text, fontSize = 16.sp)
            DocumentKind.entries.chunked(3).forEach { row ->
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    row.forEach { k -> Chip(k.label(), doc.kind == k, "hubset_doc_kind_${k.name.lowercase()}", Modifier.weight(1f)) { doc = doc.copy(kind = k) } }
                    repeat(3 - row.size) { Box(Modifier.weight(1f)) }
                }
            }
            Text(stringResource(R.string.hub_ws6_paper_expires), color = Dash.Text, fontSize = 16.sp)
            val date = DocReminder.expiresOn(doc)
            Chip(date.format(fmt), true, "hubset_doc_date", Modifier.fillMaxWidth()) {
                DatePickerDialog(context, { _, y, m, d -> doc = doc.copy(expiresOnEpochDay = LocalDate.of(y, m + 1, d).toEpochDay()) },
                    date.year, date.monthValue - 1, date.dayOfMonth).show()
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(stringResource(R.string.hub_ws6_paper_remind), color = Dash.Text, fontSize = 16.sp, modifier = Modifier.weight(1f))
                listOf(-7, 7).forEach { step ->
                    Box(Modifier.padding(start = 6.dp).size(40.dp).clip(CircleShape).background(Dash.Track)
                        .clickable { doc = doc.copy(remindDaysBefore = (doc.remindDaysBefore + step).coerceIn(0, 90)) },
                        contentAlignment = Alignment.Center) { Text(if (step < 0) "−" else "+", color = Dash.Text, fontSize = 20.sp) }
                    if (step < 0) Text(doc.remindDaysBefore.toString(), color = Dash.Teal, fontSize = 17.sp, fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(horizontal = 10.dp).testTag("hubset_doc_remind"))
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if (doc.id != 0L) {
                    TextButton(onClick = { onDelete(doc.id) }) { Text(stringResource(R.string.hub_ws6_delete), color = androidx.compose.ui.graphics.Color(0xFFEF4444)) }
                }
                Box(Modifier.weight(1f))
                TextButton(onClick = { onSave(doc) }, modifier = Modifier.testTag("hubset_doc_save")) {
                    Text(stringResource(R.string.hub_ws6_save), color = Dash.Teal, fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}

@Composable
private fun Expenses() {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val expenses by HubServices.expenses.expenses.collectAsState(initial = emptyList())
    val fills by HubServices.fuel.fills.collectAsState(initial = emptyList())
    val trips by HubServices.trips.trips.collectAsState(initial = emptyList())
    val zone = ZoneId.systemDefault()
    val month = WalletMath.month(YearMonth.now(zone), zone, fills, expenses, trips)
    var adding by remember { mutableStateOf(false) }
    val fmt = DateTimeFormatter.ofPattern("d MMM", locale())
    Group {
        Text(stringResource(R.string.hub_ws6_expenses, String.format(Locale.US, "%,d", month.total.toInt())), color = Dash.Text, fontSize = 16.sp,
            modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 14.dp, bottom = 6.dp).testTag("hubset_expenses_total"))
        expenses.take(6).forEach { e ->
            Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(Bucket.of(e.category).label() + (e.note?.let { " · $it" } ?: ""), color = Dash.Text, fontSize = 15.sp, modifier = Modifier.weight(1f))
                Text(java.time.Instant.ofEpochMilli(e.atMs).atZone(zone).format(fmt), color = Dash.Text.copy(alpha = 0.6f), fontSize = 13.sp,
                    modifier = Modifier.padding(horizontal = 10.dp))
                Text(String.format(Locale.US, "%,d", e.amountEgp.toInt()), color = Dash.Teal, fontSize = 15.sp, fontWeight = FontWeight.Bold,
                    modifier = Modifier.width(64.dp))
                Text("✕", color = Dash.Text.copy(alpha = 0.6f), fontSize = 16.sp,
                    modifier = Modifier.clip(CircleShape).clickable { scope.launch { HubServices.expenses.delete(e.id) } }.padding(8.dp)
                        .testTag("hubset_expense_del_${e.id}"))
            }
        }
        Row(Modifier.padding(horizontal = 8.dp)) {
            TextButton(onClick = { adding = true }, modifier = Modifier.testTag("hubset_expense_add")) {
                Text(stringResource(R.string.hub_ws6_add_expense), color = Dash.Teal, fontSize = 16.sp, fontWeight = FontWeight.Bold)
            }
            Box(Modifier.weight(1f))
            TextButton(onClick = {
                scope.launch {
                    val last = YearMonth.now(zone).minusMonths(1)
                    val from = last.minusMonths(1).atDay(1).atStartOfDay(zone).toInstant().toEpochMilli()
                    val events = HubServices.driveEvents.since(from).first()
                    val l100 = HubServices.fuel.litersPer100.first()
                    ReportShare.shareNow(context, MonthReports.build(last, zone, trips, fills, events, l100))
                }
            }, modifier = Modifier.testTag("hubset_report_share")) {
                Text(stringResource(R.string.hub_ws6_share_report), color = Dash.Teal, fontSize = 16.sp, fontWeight = FontWeight.Bold)
            }
        }
    }
    if (adding) ExpenseDialog(onDismiss = { adding = false }) { e ->
        scope.launch { HubServices.expenses.upsert(e) }
        adding = false
    }
}

@Composable
private fun ExpenseDialog(onDismiss: () -> Unit, onSave: (Expense) -> Unit) {
    var category by remember { mutableStateOf(ExpenseCategory.MAINTENANCE) }
    var amount by remember { mutableStateOf("") }
    var note by remember { mutableStateOf("") }
    Dialog(onDismissRequest = onDismiss) {
        Column(
            Modifier.clip(RoundedCornerShape(22.dp)).background(Dash.Tile).padding(18.dp).verticalScroll(rememberScrollState()).testTag("hubset_expense_dialog"),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            ExpenseCategory.entries.chunked(3).forEach { row ->
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    row.forEach { c -> Chip(Bucket.of(c).label(), category == c, "hubset_expense_cat_${c.name.lowercase()}", Modifier.weight(1f)) { category = c } }
                    repeat(3 - row.size) { Box(Modifier.weight(1f)) }
                }
            }
            OutlinedTextField(amount, { amount = it.filter(Char::isDigit).take(6) }, label = { Text(stringResource(R.string.hub_ws6_amount)) },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), singleLine = true,
                modifier = Modifier.fillMaxWidth().testTag("hubset_expense_amount"))
            OutlinedTextField(note, { note = it.take(40) }, label = { Text(stringResource(R.string.hub_ws6_note)) }, singleLine = true,
                modifier = Modifier.fillMaxWidth())
            Row {
                Box(Modifier.weight(1f))
                TextButton(onClick = {
                    val v = amount.toIntOrNull() ?: 0
                    if (v > 0) onSave(Expense(0, System.currentTimeMillis(), category, v.toFloat(), note.trim().ifEmpty { null }, null))
                }, modifier = Modifier.testTag("hubset_expense_save")) {
                    Text(stringResource(R.string.hub_ws6_save), color = Dash.Teal, fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}
