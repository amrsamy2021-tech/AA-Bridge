package dev.caraalink.hub.ui.ws6

import android.Manifest
import android.app.Application
import android.app.NotificationManager
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onChildAt
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import dev.caraalink.hub.core.CarDocument
import dev.caraalink.hub.core.DocumentKind
import dev.caraalink.hub.core.ExpenseCategory
import dev.caraalink.hub.core.HubBackStack
import dev.caraalink.hub.core.HubScreen
import dev.caraalink.hub.core.HubServices
import dev.caraalink.hub.core.HubSettings
import dev.caraalink.hub.core.fakes.HubFakes
import dev.caraalink.hub.ui.HubRoot
import dev.caraalink.hub.wallet.DocReminders
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.time.LocalDate

@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], application = Application::class, qualifiers = "ar-w1280dp-h720dp-land-mdpi")
class Ws6ScreensTest {

    @get:Rule val compose = createComposeRule()
    private val fakes = HubFakes.fixed()
    private lateinit var nav: HubBackStack

    @Before fun install() = HubServices.installFakes(fakes)

    private fun show(screen: HubScreen, settings: HubSettings.Values = HubSettings.Values()) {
        nav = HubBackStack(screen)
        compose.setContent { HubRoot(nav, settings = settings, clock = fakes.clock, ticking = false) }
        compose.waitForIdle()
    }

    @Test fun addingAnExpenseFromTheCarSavesIt() {
        show(HubScreen.WALLET)
        compose.onNodeWithTag("wallet_add").performClick()
        compose.onNodeWithTag("expense_cat_fines").performClick()
        listOf("2", "0", "0", "<", "5", "0").forEach { compose.onNodeWithTag("key_$it").performClick() }
        compose.onNodeWithText("250").assertExists()
        compose.onNodeWithTag("expense_save").performClick()
        compose.waitForIdle()
        val newest = runBlocking { HubServices.expenses.expenses.first() }.first()
        assertEquals(ExpenseCategory.FINES, newest.category)
        assertEquals(250f, newest.amountEgp, 0f)
        assertEquals(fakes.clock.millis(), newest.atMs)
        compose.onNodeWithTag("expense_sheet").assertDoesNotExist()
    }

    @Test fun zeroAmountIsNotSaved() {
        show(HubScreen.WALLET)
        val before = runBlocking { HubServices.expenses.expenses.first() }.size
        compose.onNodeWithTag("wallet_add").performClick()
        compose.onNodeWithTag("expense_save").performClick()
        compose.waitForIdle()
        assertEquals(before, runBlocking { HubServices.expenses.expenses.first() }.size)
        compose.onNodeWithTag("expense_sheet").assertIsDisplayed()
    }

    @Test fun walletShowsMostUrgentPaperFirstAndOpensTheReport() {
        show(HubScreen.WALLET)
        compose.onNodeWithTag("wallet_doc_1").assertIsDisplayed() // insurance, 9 days
        compose.onNodeWithTag("wallet_cost_value", useUnmergedTree = true).assertExists()
        compose.onNodeWithTag("wallet_report").performClick()
        compose.waitForIdle()
        compose.onNodeWithTag("hub_report").assertIsDisplayed()
    }

    @Test fun homeWalletTileCountsPapersDueAndCanBeHidden() {
        show(HubScreen.HOME)
        compose.onNodeWithTag("wallet_alerts", useUnmergedTree = true).onChildAt(0).assertTextEquals("1")
        compose.onNodeWithTag("tile_wallet").performClick()
        compose.waitForIdle()
        compose.onNodeWithTag("hub_wallet").assertIsDisplayed()
    }

    @Test fun walletTileHiddenWhenTurnedOff() {
        show(HubScreen.HOME, HubSettings.Values(walletOn = false))
        compose.onNodeWithTag("tile_wallet").assertDoesNotExist()
    }

    @Test fun performanceSwitchesTheChartedRun() {
        show(HubScreen.PERF)
        compose.onNodeWithText("11.4").assertExists()
        compose.onNodeWithTag("perf_mid_80_120").performClick()
        compose.waitForIdle()
        compose.onAllNodesWithText("8.9").assertCountEquals(1)
    }

    @Test fun speedoTimerOpensPerformance() {
        show(HubScreen.SPEEDO)
        compose.onNodeWithTag("speedo_best").performClick()
        compose.waitForIdle()
        compose.onNodeWithTag("hub_perf").assertIsDisplayed()
    }

    @Test fun reportStepsBackAMonth() {
        HubServices.trips = Ws6Fixtures.Trips(Ws6Fixtures.monthTrips())
        HubServices.driveEvents = Ws6Fixtures.Events(Ws6Fixtures.events())
        show(HubScreen.REPORT)
        compose.onNodeWithTag("report_score_value", useUnmergedTree = true).assertExists()
        compose.onNodeWithTag("report_prev").performClick()
        compose.waitForIdle()
        // November in the fixture: 27 × 93 km + 210 + 40.
        compose.onNodeWithText("2,761").assertExists()
    }

    @Test fun paperRemindersFireOncePerStage() = runBlocking {
        val app = ApplicationProvider.getApplicationContext<Application>()
        shadowOf(app).grantPermissions(Manifest.permission.POST_NOTIFICATIONS)
        val today = LocalDate.of(2026, 12, 5)
        val docs = listOf(
            CarDocument(1, DocumentKind.INSURANCE, null, today.plusDays(9).toEpochDay(), 14),
            CarDocument(2, DocumentKind.CAR_LICENSE, null, today.plusDays(42).toEpochDay(), 30),
        )
        assertEquals(1, DocReminders.run(app, docs, today))
        assertEquals(0, DocReminders.run(app, docs, today.plusDays(1)))
        assertEquals(1, DocReminders.run(app, docs, today.plusDays(9)))
        val nm = app.getSystemService(NotificationManager::class.java)
        assertEquals(1, shadowOf(nm).activeNotifications.size)
    }
}
