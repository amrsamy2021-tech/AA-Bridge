package dev.caraalink.hub.ui.wallet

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
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import dev.caraalink.R
import dev.caraalink.hub.core.Expense
import dev.caraalink.hub.core.ExpenseCategory
import dev.caraalink.hub.core.HubServices
import dev.caraalink.hub.ui.LocalHubClock
import dev.caraalink.hub.ui.theme.Hub
import dev.caraalink.hub.ui.theme.HubGlass
import dev.caraalink.hub.ui.theme.HubIcon
import dev.caraalink.hub.ui.theme.HubIcons
import dev.caraalink.hub.ui.theme.HubPrimaryButton
import dev.caraalink.hub.ui.theme.hubClickable
import dev.caraalink.hub.ui.theme.localDigits
import dev.caraalink.hub.ui.trips.BigValue
import dev.caraalink.hub.ui.trips.ClayTile
import dev.caraalink.hub.wallet.WalletMath.Bucket
import kotlinx.coroutines.launch

/**
 * "+ مصروف" on the car (FEATURES-v3 F5): pick what it was for, type the amount on a big keypad, save.
 * Everything is a large touch target; no keyboard, no text. A note can be added later from the phone.
 */
@Composable
fun ExpenseSheet(onClose: () -> Unit, initial: ExpenseCategory = ExpenseCategory.WASH) {
    val c = Hub.colors
    val clock = LocalHubClock.current
    val scope = rememberCoroutineScope()
    var category by remember { mutableStateOf(initial) }
    var amount by remember { mutableStateOf("") }
    val value = amount.toIntOrNull() ?: 0

    Box(
        Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.62f)).hubClickable(onClick = onClose).testTag("expense_sheet"),
        contentAlignment = Alignment.Center,
    ) {
        // The panel swallows taps so only the dimmed area outside closes the sheet.
        HubGlass(Modifier.width(1080.dp).height(600.dp).hubClickable { }, radius = 30.dp) {
            Row(Modifier.fillMaxSize().padding(28.dp), horizontalArrangement = Arrangement.spacedBy(28.dp)) {
                Column(Modifier.weight(1f).fillMaxHeight(), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                    Text(stringResource(R.string.hub_expense_title), style = Hub.type.title, color = c.textStrong)
                    CarExpenseCategories.chunked(3).forEach { row ->
                        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            row.forEach { cat ->
                                CategoryChip(cat, selected = cat == category, Modifier.weight(1f)) { category = cat }
                            }
                        }
                    }
                    Box(Modifier.fillMaxWidth().weight(1f), contentAlignment = Alignment.Center) {
                        BigValue(
                            localDigits(if (amount.isEmpty()) "0" else String.format(java.util.Locale.US, "%,d", value)), stringResource(R.string.hub_wallet_egp),
                            size = 92, color = if (value > 0) WalletAmber else c.muted, modifier = Modifier.testTag("expense_amount"),
                        )
                    }
                    Row(Modifier.fillMaxWidth().height(76.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        HubPrimaryButton(
                            onClick = {
                                if (value <= 0) return@HubPrimaryButton
                                val e = Expense(0, clock.millis(), category, value.toFloat(), null, null)
                                scope.launch { HubServices.expenses.upsert(e) }
                                onClose()
                            },
                            color = if (value > 0) WalletAmber else Color(0xFF3A4350), radius = 22.dp,
                            modifier = Modifier.weight(1.4f).fillMaxHeight().testTag("expense_save"),
                        ) {
                            Text(stringResource(R.string.hub_expense_save), style = Hub.type.heading, color = Color.White)
                        }
                        HubGlass(Modifier.weight(1f).fillMaxHeight().testTag("expense_cancel"), onClick = onClose, radius = 22.dp,
                            contentAlignment = Alignment.Center) {
                            Text(stringResource(R.string.hub_expense_cancel), style = Hub.type.heading, color = c.text)
                        }
                    }
                }
                Keypad(Modifier.width(380.dp).fillMaxHeight()) { key ->
                    amount = when (key) {
                        KEY_BACK -> amount.dropLast(1)
                        else -> (amount + key).trimStart('0').take(6)
                    }
                }
            }
        }
    }
}

private const val KEY_BACK = "<"

@Composable
private fun Keypad(modifier: Modifier, onKey: (String) -> Unit) {
    val keys = listOf("1", "2", "3", "4", "5", "6", "7", "8", "9", "00", "0", KEY_BACK)
    // Digits keep the phone-keypad order in both directions.
    androidx.compose.runtime.CompositionLocalProvider(
        androidx.compose.ui.platform.LocalLayoutDirection provides androidx.compose.ui.unit.LayoutDirection.Ltr,
    ) {
        Column(modifier, verticalArrangement = Arrangement.spacedBy(12.dp)) {
            keys.chunked(3).forEach { row ->
                Row(Modifier.weight(1f), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    row.forEach { k ->
                        HubGlass(
                            Modifier.weight(1f).fillMaxHeight().testTag("key_$k"), onClick = { onKey(k) },
                            radius = 20.dp, contentAlignment = Alignment.Center,
                        ) {
                            if (k == KEY_BACK) HubIcon(HubIcons.Back, tint = Hub.colors.text, size = 34.dp)
                            else Text(localDigits(k), style = Hub.type.headline.copy(fontWeight = FontWeight.Light), color = Hub.colors.textStrong)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun CategoryChip(cat: ExpenseCategory, selected: Boolean, modifier: Modifier, onClick: () -> Unit) {
    val bucket = Bucket.of(cat)
    val color = bucket.color()
    HubGlass(
        modifier.height(78.dp).testTag("expense_cat_${cat.name.lowercase()}"), onClick = onClick,
        hot = if (selected) color else null, radius = 20.dp,
    ) {
        Row(Modifier.fillMaxSize().padding(horizontal = 14.dp), verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            val (art, line) = bucket.art()
            ClayTile(art, line, color.copy(alpha = 0.14f), size = 46.dp, radius = 14.dp)
            Text(bucket.label(), style = Hub.type.body, color = if (selected) Hub.colors.textStrong else Hub.colors.text, maxLines = 1)
        }
    }
}

