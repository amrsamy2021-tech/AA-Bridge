package dev.caraalink.hub.ui.wallet

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.stringResource
import dev.caraalink.R
import dev.caraalink.hub.core.DocumentKind
import dev.caraalink.hub.core.ExpenseCategory
import dev.caraalink.hub.ui.theme.HubIcons
import dev.caraalink.hub.ui.theme.localDigits
import dev.caraalink.hub.wallet.WalletMath.Bucket
import java.time.LocalDate
import java.time.YearMonth
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle
import java.util.Locale

// Labels, colours and clay art shared by the WS6 car screens (wallet, report, performance) and the phone settings.

/** Spend colours: fuel amber like the Fuel tile, then one distinct hue per bucket. */
fun Bucket.color(): Color = when (this) {
    Bucket.FUEL -> Color(0xFFF59E0B)
    Bucket.MAINTENANCE -> Color(0xFF8B5CF6)
    Bucket.WASH -> Color(0xFF38BDF8)
    Bucket.PARKING -> Color(0xFF14B8A6)
    Bucket.FINES -> Color(0xFFEF4444)
    Bucket.LICENSE -> Color(0xFF3B82F6)
    Bucket.INSURANCE -> Color(0xFFEC4899)
    Bucket.TOLLS -> Color(0xFF84CC16)
    Bucket.OTHER -> Color(0xFF94A3B8)
}

/** Clay art name (`hub_ic_<name>`) and its line fallback. */
fun Bucket.art(): Pair<String, ImageVector> = when (this) {
    Bucket.FUEL -> "fuel" to HubIcons.Fuel
    Bucket.MAINTENANCE -> "maint" to HubIcons.Wrench
    Bucket.WASH -> "car" to HubIcons.Car
    Bucket.PARKING -> "pin" to HubIcons.Pin
    Bucket.FINES -> "flag" to HubIcons.Flag
    Bucket.LICENSE -> "cal" to HubIcons.Cal
    Bucket.INSURANCE -> "bell" to HubIcons.Bell
    Bucket.TOLLS -> "trips" to HubIcons.Route
    Bucket.OTHER -> "settings" to HubIcons.Settings
}

@Composable
fun Bucket.label(): String = stringResource(
    when (this) {
        Bucket.FUEL -> R.string.hub_bucket_fuel
        Bucket.MAINTENANCE -> R.string.hub_bucket_maintenance
        Bucket.WASH -> R.string.hub_bucket_wash
        Bucket.PARKING -> R.string.hub_bucket_parking
        Bucket.FINES -> R.string.hub_bucket_fines
        Bucket.LICENSE -> R.string.hub_bucket_license
        Bucket.INSURANCE -> R.string.hub_bucket_insurance
        Bucket.TOLLS -> R.string.hub_bucket_tolls
        Bucket.OTHER -> R.string.hub_bucket_other
    },
)

/** The expense kinds offered on the car, in the order of the chips (fuel has its own refuel sheet). */
val CarExpenseCategories = listOf(
    ExpenseCategory.MAINTENANCE, ExpenseCategory.WASH, ExpenseCategory.PARKING,
    ExpenseCategory.FINES, ExpenseCategory.TOLLS, ExpenseCategory.OTHER,
)

fun DocumentKind.art(): Pair<String, ImageVector> = when (this) {
    DocumentKind.INSURANCE -> "bell" to HubIcons.Bell
    DocumentKind.CAR_LICENSE -> "cal" to HubIcons.Cal
    DocumentKind.DRIVING_LICENSE -> "car" to HubIcons.Car
    DocumentKind.INSPECTION -> "maint" to HubIcons.Wrench
    DocumentKind.OTHER -> "cal" to HubIcons.Cal
}

@Composable
fun DocumentKind.label(): String = stringResource(docLabelRes(this))

fun docLabelRes(kind: DocumentKind): Int = when (kind) {
    DocumentKind.DRIVING_LICENSE -> R.string.hub_doc_driving_license
    DocumentKind.CAR_LICENSE -> R.string.hub_doc_car_license
    DocumentKind.INSURANCE -> R.string.hub_doc_insurance
    DocumentKind.INSPECTION -> R.string.hub_doc_inspection
    DocumentKind.OTHER -> R.string.hub_doc_other
}

@Composable
private fun uiLocale(): Locale = LocalConfiguration.current.locales[0] ?: Locale.getDefault()

/** "نوفمبر" / "November". */
@Composable
fun monthName(m: YearMonth): String = m.month.getDisplayName(TextStyle.FULL_STANDALONE, uiLocale())

/** "15 ديسمبر" / "15 December", Western digits. */
@Composable
fun dayMonth(d: LocalDate): String = localDigits(d.format(DateTimeFormatter.ofPattern("d MMMM", uiLocale())))

/** One decimal: "1.9", "11.4". */
@Composable
fun oneDecimal(v: Float): String = localDigits(String.format(Locale.US, "%.1f", v))

/** Two decimals for money per km: "1.92". */
@Composable
fun twoDecimals(v: Float): String = localDigits(String.format(Locale.US, "%.2f", v))

/** How many papers need attention now (reminder window or expired): the red count on the Home wallet tile. */
@Composable
fun walletAlertCount(): Int {
    val docs by dev.caraalink.hub.core.HubServices.documents.documents.collectAsState(initial = emptyList())
    val today = LocalDate.now(dev.caraalink.hub.ui.LocalHubClock.current)
    return docs.count { dev.caraalink.hub.wallet.DocReminder.stage(it, today) != dev.caraalink.hub.wallet.DocReminder.Stage.OK }
}

/** A small red count, for a tile's badge slot. */
@Composable
fun AlertCount(n: Int) {
    androidx.compose.foundation.layout.Box(
        Modifier.size(30.dp).background(Color(0xFFEF4444), androidx.compose.foundation.shape.CircleShape).testTag("wallet_alerts"),
        contentAlignment = androidx.compose.ui.Alignment.Center,
    ) {
        androidx.compose.material3.Text(localDigits(n.toString()), style = dev.caraalink.hub.ui.theme.Hub.type.label, color = Color.White)
    }
}
