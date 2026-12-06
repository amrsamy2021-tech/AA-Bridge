package dev.caraalink.hub.ui.aa

import android.app.Application
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.unit.dp
import androidx.compose.ui.test.performClick
import androidx.preference.PreferenceManager
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.github.takahirom.roborazzi.captureRoboImage
import dev.caraalink.hub.core.HubServices
import dev.caraalink.hub.core.HubSettings
import dev.caraalink.hub.core.HubSettings.AaLayout
import dev.caraalink.hub.core.MediaCmd
import dev.caraalink.hub.core.fakes.HubFakes
import dev.caraalink.hub.ui.HubCanvas
import dev.caraalink.hub.ui.LocalHubClock
import dev.caraalink.hub.ui.LocalHubSettings
import dev.caraalink.hub.ui.LocalHubTicks
import dev.caraalink.hub.ui.eq.EqSheet
import dev.caraalink.hub.ui.speedo.SpeedoStyle
import dev.caraalink.hub.ui.theme.HubTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.After
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** Goldens for the bar and the split sidebar over a stand-in Android Auto map, both car sizes, all themes. */
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], application = Application::class, qualifiers = AaScreenshotTest.SIZE_1280)
class AaScreenshotTest {

    @get:Rule val compose = createComposeRule()

    private val fakes = HubFakes.fixed()

    @Before fun installFakes() {
        HubServices.installFakes(fakes)
        fakes.drive.setSpeed(72f)
        AaSwitch.reset()
    }

    @After fun cleanUp() {
        AaSwitch.reset()
        EqSheet.close()
    }

    private var switches = 0
    private var flips = 0
    private var swaps = 0
    private val folds = mutableListOf<Boolean>()

    private fun render(
        layout: AaLayout, theme: Int, carWidthPx: Int, onHome: () -> Unit = {}, side: AaBarSide = AaBarSide.LEFT,
        collapsed: Boolean = false,
        splitSide: AaSplitSide = AaSplitSide.AA_LEFT,
    ) {
        val settings = HubSettings.Values(theme = theme, aaLayout = layout)
        compose.setContent {
            CompositionLocalProvider(
                LocalHubClock provides fakes.clock, LocalHubSettings provides settings, LocalHubTicks provides false,
            ) {
                HubTheme(theme) { HubCanvas { AaChromePreview(
                    layout, carWidthPx, onHome, side, onSwitchLayout = { switches++ }, barCollapsed = collapsed,
                    onFlip = { flips++ }, onCollapse = { folds += it },
                    splitSide = splitSide, onSwapSides = { swaps++ }, drag = NoDrag,
                ) } }
            }
        }
        compose.waitForIdle()
    }

    private fun shot(layout: AaLayout, theme: Int, carWidthPx: Int) {
        render(layout, theme, carWidthPx)
        compose.onRoot().captureRoboImage()
    }

    @Test fun barBlue1280() = shot(AaLayout.FULL_BAR, 0, 1280)
    @Test fun barGreen1280() = shot(AaLayout.FULL_BAR, 1, 1280)
    @Test fun barPurple1280() = shot(AaLayout.FULL_BAR, 2, 1280)
    @Test fun splitBlue1280() = shot(AaLayout.SPLIT, 0, 1280)
    @Test fun splitGreen1280() = shot(AaLayout.SPLIT, 1, 1280)
    @Test fun splitPurple1280() = shot(AaLayout.SPLIT, 2, 1280)

    @Test @Config(qualifiers = SIZE_1024) fun barBlue1024() = shot(AaLayout.FULL_BAR, 0, 1024)
    @Test @Config(qualifiers = SIZE_1024) fun barGreen1024() = shot(AaLayout.FULL_BAR, 1, 1024)
    @Test @Config(qualifiers = SIZE_1024) fun barPurple1024() = shot(AaLayout.FULL_BAR, 2, 1024)
    @Test @Config(qualifiers = SIZE_1024) fun splitBlue1024() = shot(AaLayout.SPLIT, 0, 1024)
    @Test @Config(qualifiers = SIZE_1024) fun splitGreen1024() = shot(AaLayout.SPLIT, 1, 1024)
    @Test @Config(qualifiers = SIZE_1024) fun splitPurple1024() = shot(AaLayout.SPLIT, 2, 1024)

    /** Nothing playing and no route: the sidebar drops those cards and keeps the rest. */
    @Test fun splitEmptyBlue1280() {
        fakes.media.set(null)
        fakes.nav.set(null)
        shot(AaLayout.SPLIT, 0, 1280)
        compose.onNodeWithTag("now_playing_card").assertDoesNotExist()
        compose.onNodeWithTag("nav_step_card").assertDoesNotExist()
    }

    @Test
    fun homeButtonOnTheBarGoesHome() {
        var home = 0
        render(AaLayout.FULL_BAR, 0, 1280, onHome = { home++ })
        compose.onNodeWithTag("aa_home").performClick()
        assertEquals(1, home)
    }

    @Test
    fun sidebarHomeAndPlayPause() {
        var home = 0
        render(AaLayout.SPLIT, 0, 1280, onHome = { home++ })
        compose.onNodeWithTag("aa_home").performClick()
        compose.onNodeWithTag("media_play_pause").performClick()
        assertEquals(1, home)
        assertEquals(listOf(MediaCmd.PLAY_PAUSE), fakes.media.sent)
    }

    @Test
    fun overSpeedWarningShowsOverAndroidAuto() {
        val beeps = intArrayOf(0)
        val sound = object : dev.caraalink.hub.ui.speedo.OverSpeedSound {
            override fun begin() {}
            override fun beep() { beeps[0]++ }
            override fun end() {}
        }
        fakes.drive.setSpeed(130f)
        val settings = HubSettings.Values(theme = 0, aaLayout = AaLayout.FULL_BAR, speedLimitKmh = 90)
        compose.setContent {
            CompositionLocalProvider(
                LocalHubClock provides fakes.clock, LocalHubSettings provides settings, LocalHubTicks provides false,
                dev.caraalink.hub.ui.speedo.LocalOverSpeedSound provides sound,
            ) {
                HubTheme(0) { HubCanvas { AaChromePreview(AaLayout.FULL_BAR, 1280, onSwitchLayout = {}) } }
            }
        }
        compose.waitForIdle()
        compose.onNodeWithTag("overspeed_banner").assertExists()
        compose.onRoot().captureRoboImage()
        compose.onNodeWithTag("overspeed_ok").performClick()
        compose.waitForIdle()
        compose.onNodeWithTag("overspeed_banner").assertDoesNotExist()
    }

    @Test
    fun barOnTheRight1280() {
        render(AaLayout.FULL_BAR, 0, 1280, side = AaBarSide.RIGHT)
        compose.onRoot().captureRoboImage()
    }

    @Test
    fun flipAndFoldButtonsOnTheBar() {
        render(AaLayout.FULL_BAR, 0, 1280)
        compose.onNodeWithTag("aa_bar_flip").performClick()
        compose.onNodeWithTag("aa_bar_collapse").performClick()
        assertEquals(1, flips)
        assertEquals(listOf(true), folds)
    }

    @Test
    fun foldedBarIsOneChipThatUnfolds() {
        render(AaLayout.FULL_BAR, 0, 1280, collapsed = true)
        compose.onNodeWithTag("aa_overlay_bar").assertDoesNotExist()
        compose.onRoot().captureRoboImage()
        compose.onNodeWithTag("aa_bar_chip").performClick()
        assertEquals(listOf(false), folds)
    }

    @Test
    fun switchButtonOnTheBar() {
        render(AaLayout.FULL_BAR, 0, 1280)
        compose.onNodeWithTag("aa_switch_layout").performClick()
        assertEquals(1, switches)
    }

    @Test
    fun switchButtonInTheSidebar() {
        render(AaLayout.SPLIT, 0, 1280)
        // Bigger gauge, smaller clock: everything still fits in 720 dp, Home included.
        val home = compose.onNodeWithTag("aa_home").getBoundsInRoot()
        val prayer = compose.onNodeWithTag("aa_sidebar_prayer").getBoundsInRoot()
        org.junit.Assert.assertTrue("Home bottom ${home.bottom}", home.bottom <= 720.dp)
        org.junit.Assert.assertTrue("prayer card above Home", prayer.bottom <= home.top)
        compose.onNodeWithTag("aa_switch_layout").performClick()
        assertEquals(1, switches)
    }

    @Test
    fun sidebarGaugeFollowsThePhoneStyle() {
        prefs().edit().putString(SpeedoStyle.PREF, SpeedoStyle.RACE.key).commit()
        render(AaLayout.SPLIT, 0, 1280)
        compose.onNodeWithTag("speed_gauge_race").assertExists()
        compose.onNodeWithTag("aa_sidebar_prayer").assertExists()
        compose.onRoot().captureRoboImage()
    }

    @Test
    fun switchingShowsAnOverlayUntilVideo() {
        assertTrue(AaSwitch.tryBegin(100_000L))
        render(AaLayout.SPLIT, 0, 1280)
        compose.onNodeWithTag(TAG_SWITCHING).assertExists()
        compose.onRoot().captureRoboImage()
        AaSwitch.done()
        compose.waitForIdle()
        compose.onNodeWithTag(TAG_SWITCHING).assertDoesNotExist()
    }

    @Test
    fun equalizerOpensOverAndroidAutoFromTheSidebar() {
        render(AaLayout.SPLIT, 0, 1280)
        compose.onNodeWithTag("eq_open").performClick()
        compose.waitForIdle()
        compose.onNodeWithTag("eq_sheet").assertExists()
        compose.onRoot().captureRoboImage()
    }

    @Test
    fun equalizerOpensFromTheBar() {
        render(AaLayout.FULL_BAR, 0, 1280)
        compose.onNodeWithTag("eq_open").performClick()
        compose.waitForIdle()
        compose.onNodeWithTag("eq_sheet").assertExists()
    }

    @Test
    fun splitWithAndroidAutoOnTheRight() {
        render(AaLayout.SPLIT, 0, 1280, splitSide = AaSplitSide.AA_RIGHT)
        compose.onRoot().captureRoboImage()
        compose.onNodeWithTag("aa_split_swap").performClick()
        assertEquals(1, swaps)
    }

    @Test
    fun barHasAGripToMoveIt() {
        render(AaLayout.FULL_BAR, 0, 1280)
        compose.onNodeWithTag("aa_bar_grip").assertExists()
    }

    @Test
    fun sidebarGaugeDefaultsToCockpit() {
        prefs().edit().remove(SpeedoStyle.PREF).commit()
        render(AaLayout.SPLIT, 0, 1280)
        compose.onNodeWithTag("speed_gauge").assertExists()
    }

    private fun prefs() = PreferenceManager.getDefaultSharedPreferences(ApplicationProvider.getApplicationContext<Application>())

    companion object {
        const val SIZE_1280 = "ar-w1280dp-h720dp-land-mdpi"
        const val SIZE_1024 = "ar-w1024dp-h600dp-land-mdpi"
    }

    /** Shows the grip; the screenshots don't drag. */
    private object NoDrag : BarDrag {
        override fun start(at: Offset) = Unit
        override fun move(at: Offset) = Unit
        override fun end(completed: Boolean) = Unit
    }
}
