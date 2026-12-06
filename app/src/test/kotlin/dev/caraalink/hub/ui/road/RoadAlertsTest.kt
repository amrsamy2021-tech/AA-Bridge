package dev.caraalink.hub.ui.road

import android.app.Application
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.preference.PreferenceManager
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.github.takahirom.roborazzi.captureRoboImage
import dev.caraalink.hub.core.FatigueAlert
import dev.caraalink.hub.core.FatigueReason
import dev.caraalink.hub.core.Hazard
import dev.caraalink.hub.core.HazardAhead
import dev.caraalink.hub.core.HazardKind
import dev.caraalink.hub.core.HazardSource
import dev.caraalink.hub.core.HubBackStack
import dev.caraalink.hub.core.HubScreen
import dev.caraalink.hub.core.HubServices
import dev.caraalink.hub.core.HubSettings
import dev.caraalink.hub.core.HubSettings.AaLayout
import dev.caraalink.hub.core.LimitSource
import dev.caraalink.hub.core.RestStop
import dev.caraalink.hub.core.RestStopKind
import dev.caraalink.hub.core.RoadSource
import dev.caraalink.hub.core.RoadState
import dev.caraalink.hub.core.fakes.HubFakes
import dev.caraalink.hub.ui.HubCanvas
import dev.caraalink.hub.ui.HubRoot
import dev.caraalink.hub.ui.LocalHubClock
import dev.caraalink.hub.ui.LocalHubSettings
import dev.caraalink.hub.ui.LocalHubTicks
import dev.caraalink.hub.ui.aa.AaChromePreview
import dev.caraalink.hub.ui.aa.BarDrag
import dev.caraalink.hub.ui.phone.RoadSettingsGroup
import dev.caraalink.hub.ui.theme.HubTheme
import dev.caraalink.ui.theme.Dash
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * WS7 road alerts on the car (mockups 02, 10, 12) over Android Auto and over the Hub, both car sizes, plus the
 * phone settings group. Files: src/test/screenshots/ws7_<name>.png
 */
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], application = Application::class, qualifiers = RoadAlertsTest.SIZE_1280)
class RoadAlertsTest {

    @get:Rule val compose = createComposeRule()

    private val fakes = HubFakes.fixed()

    /** Records the driver's actions instead of touching a database. */
    private class SpyRoad : RoadSource {
        val state = MutableStateFlow(RoadState())
        override val road: StateFlow<RoadState> = state
        val calls = ArrayList<String>()
        override suspend fun addCameraHere(): Long? { calls += "add"; return 7 }
        override suspend fun undoAddCamera(id: Long) { calls += "undo:$id" }
        override suspend fun notABump(id: Long) { calls += "notBump:$id" }
        override fun snoozeFatigue() { calls += "snooze" }
        override fun dismissFatigue() { calls += "stop" }
    }

    private val road = SpyRoad()

    @Before fun install() {
        HubServices.installFakes(fakes)
        HubServices.road = road
        fakes.drive.setSpeed(55f) // under every limit below, so the over-speed glow stays out of the goldens
    }

    private fun hazard(id: Long, kind: HazardKind, source: HazardSource, limit: Int? = null, hits: Int = 0) =
        Hazard(id, kind, source, 30.05, 31.30, null, limit, hits, 0, null)

    private val camera = HazardAhead(hazard(11, HazardKind.CAMERA, HazardSource.OSM, limit = 80), 350)
    private val userCamera = HazardAhead(hazard(12, HazardKind.CAMERA, HazardSource.USER), 180)
    private val bump = HazardAhead(hazard(21, HazardKind.BUMP, HazardSource.LEARNED, hits = 3), 120)
    private val fatigue = FatigueAlert(FatigueReason.NIGHT_DRIVE, 130, RestStop("استراحة الريست", RestStopKind.REST_AREA, 30.1, 31.4, 6_400))

    private fun overAa(state: RoadState, carWidthPx: Int = 1280, layout: AaLayout = AaLayout.FULL_BAR, theme: Int = 0) {
        road.state.value = state
        val settings = HubSettings.Values(theme = theme, aaLayout = layout)
        compose.setContent {
            CompositionLocalProvider(LocalHubClock provides fakes.clock, LocalHubSettings provides settings, LocalHubTicks provides false) {
                HubTheme(theme) { HubCanvas { AaChromePreview(layout, carWidthPx, {}, onSwitchLayout = {}, drag = NoDrag) } }
            }
        }
        compose.waitForIdle()
    }

    private fun overHub(state: RoadState, screen: HubScreen = HubScreen.HOME, theme: Int = 0) {
        road.state.value = state
        compose.setContent {
            HubRoot(HubBackStack(start = screen), settings = HubSettings.Values(theme = theme), clock = fakes.clock, ticking = false)
        }
        compose.waitForIdle()
    }

    private fun shot(name: String) = compose.onRoot().captureRoboImage("src/test/screenshots/ws7_$name.png")

    // ── Goldens ──

    @Test fun cameraOverAa1280() {
        overAa(RoadState(limitKmh = 80, limitSource = LimitSource.OSM, nextCamera = camera))
        compose.onNodeWithTag("road_camera").assertExists()
        compose.onAllNodesWithTag("road_limit_sign").assertCountEquals(2) // the bar's sign + the camera card's
        shot("camera_aa_1280")
    }

    @Test @Config(qualifiers = SIZE_1024) fun cameraOverAa1024() {
        overAa(RoadState(limitKmh = 80, limitSource = LimitSource.OSM, nextCamera = camera), carWidthPx = 1024)
        shot("camera_aa_1024")
    }

    @Test fun cameraAndBumpInSplit1280() {
        overAa(RoadState(limitKmh = 60, nextCamera = userCamera, nextBump = bump), layout = AaLayout.SPLIT)
        shot("camera_bump_split_1280")
    }

    @Test fun bumpOverAa1280() {
        overAa(RoadState(nextBump = bump))
        shot("bump_aa_1280")
    }

    @Test fun fatigueOverAa1280() {
        overAa(RoadState(fatigue = fatigue))
        shot("rest_aa_1280")
    }

    @Test @Config(qualifiers = SIZE_1024) fun fatigueOverAa1024() {
        overAa(RoadState(fatigue = fatigue.copy(reason = FatigueReason.LONG_DRIVE)), carWidthPx = 1024)
        shot("rest_aa_1024")
    }

    private fun cameraOnHome(theme: Int) {
        overHub(RoadState(limitKmh = 60, limitSource = LimitSource.DEFAULT, nextCamera = camera), theme = theme)
        shot("camera_home_1280_t$theme")
    }

    @Test fun cameraOnHomeBlue() = cameraOnHome(0)
    @Test fun cameraOnHomeGreen() = cameraOnHome(1)
    @Test fun cameraOnHomePurple() = cameraOnHome(2)

    @Test fun savedToastWithUndo1280() {
        overAa(RoadState(limitKmh = 80, justAddedCameraId = 7))
        shot("saved_aa_1280")
    }

    // ── Behaviour ──

    @Test fun pinOnTheBarAddsACamera() {
        overAa(RoadState())
        compose.onNodeWithTag("road_pin").performClick()
        compose.waitForIdle()
        assertEquals(listOf("add"), road.calls)
    }

    @Test fun pinInTheSidebarAddsACamera() {
        overAa(RoadState(), layout = AaLayout.SPLIT)
        compose.onNodeWithTag("road_pin").performClick()
        compose.waitForIdle()
        assertEquals(listOf("add"), road.calls)
    }

    @Test fun undoNotABumpSnoozeAndStop() {
        overAa(RoadState(nextBump = bump, justAddedCameraId = 7))
        compose.onNodeWithTag("road_undo").performClick()
        compose.onNodeWithTag("road_not_bump").performClick()
        road.state.value = RoadState(fatigue = fatigue)
        compose.waitForIdle()
        compose.onNodeWithTag("road_rest_snooze").performClick()
        compose.onNodeWithTag("road_rest_stop_now").performClick()
        compose.waitForIdle()
        assertEquals(listOf("undo:7", "notBump:21", "snooze", "stop"), road.calls)
    }

    @Test fun overSpeedUsesTheRoadLimit() {
        // Setting 90, road 60, driving 72: the warning is for the road.
        fakes.drive.setSpeed(72f)
        overAa(RoadState(limitKmh = 60, limitSource = LimitSource.OSM))
        compose.onNodeWithTag("overspeed_banner").assertExists()
        road.state.value = RoadState() // limit unknown: back to the phone's 90
        compose.waitForIdle()
        compose.onNodeWithTag("overspeed_banner").assertDoesNotExist()
    }

    @Test fun camerasOffHidesPinAndIgnoresRoadLimit() {
        fakes.drive.setSpeed(72f)
        road.state.value = RoadState(limitKmh = 60)
        val settings = HubSettings.Values(aaLayout = AaLayout.FULL_BAR, camerasOn = false)
        compose.setContent {
            CompositionLocalProvider(LocalHubClock provides fakes.clock, LocalHubSettings provides settings, LocalHubTicks provides false) {
                HubTheme(0) { HubCanvas { AaChromePreview(AaLayout.FULL_BAR, 1280, {}, onSwitchLayout = {}, drag = NoDrag) } }
            }
        }
        compose.onNodeWithTag("road_pin").assertDoesNotExist()
        compose.onNodeWithTag("overspeed_banner").assertDoesNotExist()
        assertEquals(90, effectiveLimitKmh(RoadState(limitKmh = 60), camerasOn = false, settingKmh = 90))
        assertEquals(60, effectiveLimitKmh(RoadState(limitKmh = 60), camerasOn = true, settingKmh = 90))
        assertEquals(90, effectiveLimitKmh(RoadState(), camerasOn = true, settingKmh = 90))
    }

    @Test fun phoneSettingsGroup() {
        val prefs = PreferenceManager.getDefaultSharedPreferences(ApplicationProvider.getApplicationContext())
        prefs.edit().clear().commit()
        compose.setContent {
            Column(Modifier.background(Dash.Background).verticalScroll(rememberScrollState())) { RoadSettingsGroup(liveData = false) }
        }
        compose.onNodeWithTag("hubset_road_warn_800").performClick()
        compose.onNodeWithTag("hubset_road_bumps").performClick()
        compose.onNodeWithTag("hubset_road_limits").performScrollTo().performClick()
        compose.onNodeWithTag("hubset_road_limit_primary").performScrollTo()
        compose.waitForIdle()
        assertEquals(800, HubSettings.read(prefs).cameraWarnM)
        assertFalse(HubSettings.read(prefs).bumpsOn)
        compose.onRoot().captureRoboImage("src/test/screenshots/ws7_phone_road.png")
    }

    companion object {
        const val SIZE_1280 = "ar-w1280dp-h720dp-land-mdpi"
        const val SIZE_1024 = "ar-w1024dp-h600dp-land-mdpi"
    }

    /** Shows the grip; the screenshots don't drag. */
    private object NoDrag : BarDrag {
        override fun start() = Unit
        override fun move() = Unit
        override fun end() = Unit
    }
}
