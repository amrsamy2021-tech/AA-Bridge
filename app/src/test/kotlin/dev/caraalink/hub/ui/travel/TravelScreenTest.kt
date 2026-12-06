package dev.caraalink.hub.ui.travel

import android.app.Application
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.hasAnyDescendant
import androidx.preference.PreferenceManager
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import dev.caraalink.hub.core.HubBackStack
import dev.caraalink.hub.core.HubScreen
import dev.caraalink.hub.core.HubServices
import dev.caraalink.hub.core.HubSettings
import dev.caraalink.hub.core.fakes.HubFakes
import dev.caraalink.hub.travel.TravelServices
import dev.caraalink.hub.ui.HubRoot
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/** Travel mode on the car: pick, numbers, end with confirmation, the Trips entry and the Maps auto-start pill. */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [34], application = Application::class, qualifiers = "ar-w1280dp-h720dp-land-mdpi")
class TravelScreenTest {
    @get:Rule val compose = createComposeRule()
    private val fakes = HubFakes.fixed()
    private val source = FixedTravelSource()

    @Before fun setUp() {
        PreferenceManager.getDefaultSharedPreferences(ApplicationProvider.getApplicationContext()).edit().clear().commit()
        HubServices.installFakes(fakes)
        TravelServices.override = source
    }

    @After fun tearDown() { TravelServices.override = null }

    private fun show(start: HubScreen): HubBackStack {
        val nav = HubBackStack(start = HubScreen.HOME).also { if (start != HubScreen.HOME) it.go(start) }
        compose.setContent { HubRoot(nav, settings = HubSettings.Values(), clock = fakes.clock, ticking = false) }
        compose.waitForIdle()
        return nav
    }

    @Test fun picking_a_place_starts_the_trip() {
        show(HubScreen.TRAVEL)
        compose.onNodeWithTag("travel_picker").assertIsDisplayed()
        compose.onNodeWithTag("travel_place_الإسكندرية").performClick()
        assertEquals(listOf("الإسكندرية"), source.started.map { it.name })
    }

    @Test fun dashboard_shows_the_plan() {
        source.set(TravelSamples.active(fakes.clock.millis()))
        show(HubScreen.TRAVEL)
        compose.onNodeWithTag("travel_km").assert(hasAnyDescendant(hasText("167")))
        compose.onNodeWithTag("travel_cams").assertIsDisplayed()
        compose.onNodeWithTag("travel_fuel").assertIsDisplayed()
        compose.onNodeWithTag("travel_weather").assertIsDisplayed()
        compose.onNodeWithText("شبورة").assertIsDisplayed()
        compose.onNodeWithTag("travel_arrival").assertIsDisplayed()
    }

    @Test fun ending_needs_a_second_tap() {
        source.set(TravelSamples.active(fakes.clock.millis()))
        val nav = show(HubScreen.TRAVEL)
        compose.onNodeWithTag("travel_end").performClick()
        assertEquals(0, source.ended)
        compose.onNodeWithTag("travel_end").performClick()
        assertEquals(1, source.ended)
        assertEquals(HubScreen.HOME, nav.current.value)
    }

    @Test fun trips_screen_opens_travel() {
        val nav = show(HubScreen.TRIPS)
        compose.onNodeWithTag("trips_travel").performClick()
        compose.waitForIdle()
        assertEquals(HubScreen.TRAVEL, nav.current.value)
    }

    @Test fun maps_auto_start_shows_a_pill_that_opens_travel() {
        source.set(TravelSamples.mapsOnly(fakes.clock.millis()))
        val nav = show(HubScreen.HOME)
        compose.onNodeWithTag("travel_banner").assertIsDisplayed().performClick()
        compose.waitForIdle()
        assertEquals(HubScreen.TRAVEL, nav.current.value)
        compose.onNodeWithTag("travel_pick").assertIsDisplayed()
    }
}
