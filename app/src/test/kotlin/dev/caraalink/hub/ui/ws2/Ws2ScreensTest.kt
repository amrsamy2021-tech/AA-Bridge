package dev.caraalink.hub.ui.ws2

import android.app.Application
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.hasAnyDescendant
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.click
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeLeft
import androidx.compose.ui.test.swipeRight
import androidx.preference.PreferenceManager
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import dev.caraalink.hub.calc.Ws2Prefs
import dev.caraalink.hub.core.HubBackStack
import dev.caraalink.hub.core.HubScreen
import dev.caraalink.hub.core.HubServices
import dev.caraalink.hub.core.HubSettings
import dev.caraalink.hub.core.fakes.HubFakes
import dev.caraalink.hub.ui.HubRoot
import dev.caraalink.hub.ui.welcome.WelcomeTestHooks
import dev.caraalink.hub.ui.welcome.wrapFrame
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.After
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** C-4, C-5, C-6 and touch targets for the WS2 screens. */
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], application = Application::class, qualifiers = "ar-w1280dp-h720dp-land-mdpi")
class Ws2ScreensTest {
    @get:Rule val compose = createComposeRule()
    private val fakes = HubFakes.fixed()
    private val settings = HubSettings.Values(ownerName = "عمرو")

    @Before fun setUp() {
        HubServices.installFakes(fakes)
        // No text-to-speech in unit tests: Welcome paces the dua with its own timer.
        PreferenceManager.getDefaultSharedPreferences(ApplicationProvider.getApplicationContext())
            .edit().putBoolean(Ws2Prefs.DUA_VOICE, false).commit()
        // The shipped MP4 cannot be decoded under Robolectric: Welcome without the car unless a test gives frames.
        WelcomeTestHooks.bundledCar = false
    }

    @After fun tearDown() { WelcomeTestHooks.bundledCar = true }

    /** A tap on empty background (the top-left corner), away from the dua button. */
    private fun tapBackground() =
        compose.onNodeWithTag("hub_welcome").performTouchInput { click(Offset(12f, 12f)) }

    private fun render(nav: HubBackStack, ticking: Boolean = false) {
        compose.setContent { HubRoot(nav, settings = settings, clock = fakes.clock, ticking = ticking) }
        compose.waitForIdle()
    }

    // C-5 (PLAN §8 row 4c): owner name in the greeting; Welcome waits for a tap, long after the dua.
    @Test fun welcomeGreetsOwnerAndWaitsForTap() {
        compose.mainClock.autoAdvance = false
        val nav = HubBackStack(HubScreen.WELCOME)
        render(nav, ticking = true)
        compose.mainClock.advanceTimeBy(100)
        compose.onNodeWithTag("welcome_greeting", useUnmergedTree = true).assertTextContains("مساء الخير يا عمرو")
        compose.mainClock.advanceTimeBy(30_000)
        assertEquals(HubScreen.WELCOME, nav.current.value)
        tapBackground()
        compose.mainClock.advanceTimeBy(100)
        assertEquals(HubScreen.HOME, nav.current.value)
    }

    // Row 21: no dua until the button is tapped; a second tap stops it; the button never leaves Welcome.
    @Test fun duaPlaysOnlyOnButton() {
        compose.mainClock.autoAdvance = false
        val nav = HubBackStack(HubScreen.WELCOME)
        render(nav, ticking = true)
        compose.mainClock.advanceTimeBy(30_000)
        compose.onNodeWithTag("welcome_dua_line", useUnmergedTree = true).assertDoesNotExist()
        compose.onNodeWithTag("welcome_dua_button").performClick()
        compose.mainClock.advanceTimeBy(500)
        compose.onNodeWithTag("welcome_dua_line", useUnmergedTree = true).assertExists()
        assertEquals(HubScreen.WELCOME, nav.current.value)
        compose.onNodeWithTag("welcome_dua_button").performClick()
        compose.mainClock.advanceTimeBy(500)
        compose.onNodeWithTag("welcome_dua_line", useUnmergedTree = true).assertDoesNotExist()
        assertEquals(HubScreen.WELCOME, nav.current.value)
    }

    // Row 4c safety exception: once the car is moving faster than 10 km/h, Home on its own.
    @Test fun welcomeGoesHomeWhenDrivingOff() {
        val nav = HubBackStack(HubScreen.WELCOME)
        render(nav)
        fakes.drive.setSpeed(8f)
        compose.waitForIdle()
        assertEquals(HubScreen.WELCOME, nav.current.value)
        fakes.drive.setSpeed(14f)
        compose.waitForIdle()
        assertEquals(HubScreen.HOME, nav.current.value)
    }

    // Row 4b/4d: with a car clip the car stage shows; a drag turns the car and does not start the drive.
    @Test fun welcomeCarDragDoesNotLeave() {
        WelcomeTestHooks.carFrames = testCarFrames()
        try {
            val nav = HubBackStack(HubScreen.WELCOME)
            render(nav)
            compose.onNodeWithTag("welcome_car", useUnmergedTree = true).assertExists()
            compose.onNodeWithTag("welcome_car", useUnmergedTree = true).performTouchInput { swipeLeft(); swipeRight() }
            compose.waitForIdle()
            assertEquals(HubScreen.WELCOME, nav.current.value)
            tapBackground()
            compose.waitForIdle()
            assertEquals(HubScreen.HOME, nav.current.value)
        } finally {
            WelcomeTestHooks.carFrames = null
        }
    }

    // Row 5: the turntable is a seamless loop, so the spin and the drag wrap around.
    @Test fun carFramesWrapAround() {
        assertEquals(1, wrapFrame(0, 1, 5))
        assertEquals(0, wrapFrame(4, 1, 5))
        assertEquals(3, wrapFrame(1, -3, 5))
        assertEquals(0, wrapFrame(0, 1, 1))
    }

    @Test fun welcomeTapGoesHome() {
        val nav = HubBackStack(HubScreen.WELCOME)
        render(nav)
        tapBackground()
        compose.waitForIdle()
        assertEquals(HubScreen.HOME, nav.current.value)
        assertEquals(listOf(HubScreen.HOME), nav.screens)
    }

    @Test fun welcomeShowsNeutralLogoWithoutPickedImage() {
        render(HubBackStack(HubScreen.WELCOME))
        compose.onNodeWithTag("welcome_neutral_logo", useUnmergedTree = true).assertExists()
    }

    // PLAN §8 row 1: a logo picked on the phone replaces the neutral mark (nothing brand-related in the repo).
    @Test fun welcomeShowsPickedLogo() {
        val app = ApplicationProvider.getApplicationContext<Application>()
        val file = java.io.File(app.filesDir, "hub/welcome_logo").apply { parentFile!!.mkdirs() }
        val bmp = android.graphics.Bitmap.createBitmap(900, 200, android.graphics.Bitmap.Config.ARGB_8888)
        bmp.eraseColor(0xFFE0463A.toInt())
        file.outputStream().use { bmp.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, it) }
        PreferenceManager.getDefaultSharedPreferences(app).edit().putString(Ws2Prefs.WELCOME_LOGO, file.absolutePath).commit()
        render(HubBackStack(HubScreen.WELCOME))
        compose.waitUntil(5_000) {
            compose.onAllNodesWithTag("welcome_picked_logo", useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty()
        }
        compose.onNodeWithTag("welcome_neutral_logo", useUnmergedTree = true).assertDoesNotExist()
    }

    // C-6: each tile opens its screen; BACK returns Home.
    @Test fun everyTileOpensItsScreenAndBackReturns() {
        val tiles = mapOf(
            "tile_trips" to HubScreen.TRIPS, "tile_prayer" to HubScreen.PRAYER, "tile_video" to HubScreen.VIDEO,
            "tile_maint" to HubScreen.MAINT, "tile_fuel" to HubScreen.FUEL,
            "home_speed" to HubScreen.SPEEDO, "home_next_prayer" to HubScreen.PRAYER, "home_qibla" to HubScreen.PRAYER,
        )
        fakes.nav.set(null)
        val nav = HubBackStack()
        render(nav)
        for ((tag, screen) in tiles) {
            compose.onNodeWithTag(tag).performClick()
            compose.waitForIdle()
            assertEquals(tag, screen, nav.current.value)
            assertTrue(nav.back())
            compose.waitForIdle()
            assertEquals(HubScreen.HOME, nav.current.value)
        }
    }

    @Test fun prayerBackButtonReturnsHome() {
        val nav = HubBackStack()
        render(nav)
        nav.go(HubScreen.PRAYER)
        compose.waitForIdle()
        compose.onNodeWithTag("hub_back").performClick()
        compose.waitForIdle()
        assertEquals(HubScreen.HOME, nav.current.value)
    }

    @Test fun navStepReplacesQiblaWhileNavigating() {
        render(HubBackStack())
        compose.onNodeWithTag("home_nav").assertExists()
        compose.onNodeWithTag("home_qibla").assertDoesNotExist()
        fakes.nav.set(null)
        compose.waitForIdle()
        compose.onNodeWithTag("home_qibla").assertExists()
    }

    @Test fun prayerScreenHighlightsNextAndTogglesAdhan() {
        val nav = HubBackStack(HubScreen.PRAYER)
        render(nav)
        compose.onNode(hasTestTag("prayer_next") and hasAnyDescendant(hasText("المغرب")), useUnmergedTree = true).assertExists()
        compose.onNodeWithTag("adhan_toggle").performClick()
        compose.waitForIdle()
        val prefs = PreferenceManager.getDefaultSharedPreferences(ApplicationProvider.getApplicationContext<Application>())
        assertTrue(prefs.getBoolean(HubSettings.ADHAN_ENABLED, false))
        // Row 9: each prayer picks its voice; row 10: the Sha'rawi dua toggle.
        compose.onNode(hasContentDescription("تنبيه") and hasAnyAncestor(hasTestTag("adhan_dhuhr")), useUnmergedTree = true).performClick()
        compose.onNodeWithTag("adhan_dua").performClick()
        compose.waitForIdle()
        assertEquals("beep", prefs.getString("hub_adhan_dhuhr", null))
        assertEquals(false, prefs.getBoolean("hub_adhan_dua_after", true))
    }

    @Test fun waitingTapGoesHome() {
        val nav = HubBackStack(HubScreen.WAITING)
        render(nav)
        compose.onNodeWithTag("waiting_now_playing", useUnmergedTree = true).assertExists()
        compose.onNodeWithTag("hub_waiting").performClick()
        compose.waitForIdle()
        assertEquals(HubScreen.HOME, nav.current.value)
    }

    // C-4: red edge and banner over each WS2 screen while over the limit; gone after.
    @Test fun overLimitEdgeOnHome() = edgeOn(HubScreen.HOME)
    @Test fun overLimitEdgeOnPrayer() = edgeOn(HubScreen.PRAYER)
    @Test fun overLimitEdgeOnWaiting() = edgeOn(HubScreen.WAITING)

    private fun edgeOn(screen: HubScreen) {
        render(HubBackStack(screen))
        fakes.drive.setSpeed(120f)
        compose.waitForIdle()
        compose.onNodeWithTag("over_limit_banner").assertExists()
        fakes.drive.setSpeed(40f)
        compose.waitForIdle()
        compose.onNodeWithTag("over_limit_banner").assertDoesNotExist()
    }

    // PLAN 5.2: every touch target on Home is at least 64 dp.
    @Test fun homeTouchTargetsAreBigEnough() {
        fakes.nav.set(null)
        render(HubBackStack())
        for (tag in listOf("tile_aa", "tile_trips", "tile_prayer", "tile_video", "tile_maint", "tile_fuel",
            "home_speed", "home_next_prayer", "home_qibla")) {
            val b = compose.onNodeWithTag(tag).fetchSemanticsNode().boundsInRoot
            val dp = compose.density.density
            assertTrue("$tag is ${b.width / dp}x${b.height / dp} dp", b.width / dp >= 63.5f && b.height / dp >= 63.5f)
        }
    }
}

/** A stand-in for the user's car clip: a few frames of a pale shape that slides, enough to test the stage. */
internal fun testCarFrames(): List<androidx.compose.ui.graphics.ImageBitmap> = (0 until 8).map { i ->
    val bmp = android.graphics.Bitmap.createBitmap(900, 506, android.graphics.Bitmap.Config.ARGB_8888)
    val cv = android.graphics.Canvas(bmp)
    cv.drawColor(0xFF05080C.toInt())
    val p = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply { color = 0xFFDDE3E8.toInt() }
    val dx = i * 12f
    cv.drawRoundRect(android.graphics.RectF(200f + dx, 210f, 700f + dx, 360f), 60f, 60f, p)
    cv.drawRoundRect(android.graphics.RectF(300f + dx, 150f, 590f + dx, 240f), 50f, 50f, p)
    p.color = 0xFF1A1F24.toInt()
    cv.drawCircle(300f + dx, 360f, 48f, p)
    cv.drawCircle(600f + dx, 360f, 48f, p)
    bmp.asImageBitmap()
}
