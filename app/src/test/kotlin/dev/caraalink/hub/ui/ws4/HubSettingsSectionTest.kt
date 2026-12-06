package dev.caraalink.hub.ui.ws4

import android.app.Application
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.preference.PreferenceManager
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.github.takahirom.roborazzi.captureRoboImage
import dev.caraalink.hub.core.HubSettings
import dev.caraalink.hub.ui.fuel.FuelGrade
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.flow.first
import dev.caraalink.hub.ui.fuel.Refuel
import dev.caraalink.hub.core.fakes.HubFakes
import dev.caraalink.hub.core.HubServices
import dev.caraalink.hub.ui.phone.HubPhoneKeys
import dev.caraalink.hub.ui.phone.HubSettingsSection
import dev.caraalink.hub.ui.phone.HubSettingsStore
import dev.caraalink.ui.theme.Dash
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** The phone-side Hub settings: taps persist, and a golden of the section on a phone. */
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], application = Application::class, qualifiers = "ar-w411dp-h1600dp-port-xxhdpi")
class HubSettingsSectionTest {

    @get:Rule val compose = createComposeRule()
    private val prefs = PreferenceManager.getDefaultSharedPreferences(ApplicationProvider.getApplicationContext())
    private val store = HubSettingsStore(prefs)

    @Before fun clean() { prefs.edit().clear().commit() }

    private fun show() {
        compose.setContent {
            Column(Modifier.background(Dash.Background).verticalScroll(rememberScrollState())) { HubSettingsSection(store) }
        }
        compose.waitForIdle()
    }

    @Test fun tapsAreSaved() {
        show()
        compose.onNodeWithTag("hubset_theme_2").performScrollTo().performClick()
        compose.onNodeWithTag("hubset_limit_plus").performScrollTo().performClick()
        compose.onNodeWithTag("hubset_aa_plain").performScrollTo().performClick()
        compose.onNodeWithTag("hubset_hijri_minus").performScrollTo().performClick()
        compose.onNodeWithTag("hubset_fuel_92_plus").performScrollTo().performClick()
        compose.onNodeWithTag("hubset_fuel_95_minus").performScrollTo().performClick()
        compose.onNodeWithTag("hubset_dua_voice").performScrollTo().performClick()
        compose.onNodeWithTag("hubset_speedo_lux").performScrollTo().performClick()
        compose.waitForIdle()

        val v = HubSettings.read(prefs)
        assertEquals(2, v.theme)
        assertEquals(95, v.speedLimitKmh)
        assertEquals(HubSettings.AaLayout.PLAIN, v.aaLayout)
        assertEquals(-1, v.hijriOffsetDays)
        assertEquals(19.5f, v.fuelPriceEgpPerL, 0f)
        assertEquals(20.75f, store.fuelPrice(FuelGrade.G95), 0f)
        assertFalse(store.duaVoice())
        assertEquals("lux", prefs.getString("hub_speedo_style", null))
    }

    @Test fun androidAutoChoicesAreSaved() {
        show()
        compose.onNodeWithTag("hubset_keyboard_parked").performScrollTo().performClick()
        compose.onNodeWithTag("hubset_aa_split").performScrollTo().performClick()
        compose.waitForIdle()
        compose.onNodeWithTag("hubset_split_aa_right").performScrollTo().performClick()
        compose.waitForIdle()
        assertEquals("parked", prefs.getString("hub_aa_keyboard", null))
        assertEquals("aa_right", prefs.getString("hub_aa_split_side", null))
    }

    @Test fun hubOffHidesEverythingElse() {
        show()
        compose.onNodeWithTag("hubset_enabled").performClick()
        compose.waitForIdle()
        assertFalse(HubSettings.read(prefs).hubEnabled)
        compose.onNodeWithTag("hubset_theme_preview").assertDoesNotExist()
    }

    @Test fun adhanPerPrayerIsSaved() {
        store.setAdhan(true)
        show()
        compose.onNodeWithTag("hubset_adhan_fajr_beep").performScrollTo().performClick()
        compose.onNodeWithTag("hubset_adhan_isha_off").performScrollTo().performClick()
        compose.onNodeWithTag("hubset_adhan_dua_after").performScrollTo().performClick()
        compose.waitForIdle()
        assertEquals(HubPhoneKeys.ADHAN_BEEP, store.adhanVoice("fajr"))
        assertEquals(HubPhoneKeys.ADHAN_OFF, store.adhanVoice("isha"))
        assertEquals(HubPhoneKeys.ADHAN_MENSHAWY, store.adhanVoice("maghrib"))
        assertFalse(store.adhanDuaAfter())
        compose.onNodeWithTag("hubset_adhan_isha_play").assertDoesNotExist()
        compose.onNodeWithTag("hubset_adhan_refaat_pick").assertDoesNotExist()
        compose.onNodeWithTag("hubset_adhan_advanced").performScrollTo().performClick()
        compose.onNodeWithTag("hubset_adhan_refaat_pick").assertExists()
    }

    @Test fun phoneAdhanGolden() {
        store.setAdhan(true)
        show()
        compose.onNodeWithTag("hubset_adhan_maghrib_off").performScrollTo()
        compose.waitForIdle()
        compose.onRoot().captureRoboImage("src/test/screenshots/ws4_phone_adhan.png")
    }

    @Test fun phoneFuelLogAddsAndEdits() {
        val fakes = HubFakes.fixed()
        HubServices.installFakes(fakes)
        val before = runBlocking { HubServices.fuel.fills.first() }
        compose.setContent {
            Column(Modifier.background(Dash.Background).verticalScroll(rememberScrollState())) { HubSettingsSection(store, liveData = true) }
        }
        compose.waitForIdle()
        compose.onNodeWithTag("hubset_fuel_add").performScrollTo().performClick()
        compose.waitForIdle()
        compose.onNodeWithTag("fuel_grade_95").performClick()
        compose.onNodeWithTag("fuel_chip_800").performClick()
        compose.waitForIdle()
        compose.onNodeWithTag("fuel_quick_add").captureRoboImage("src/test/screenshots/ws4_phone_refuel.png")
        compose.onNodeWithTag("fuel_save").performClick()
        compose.waitForIdle()
        val after = runBlocking { HubServices.fuel.fills.first() }
        assertEquals(before.size + 1, after.size)
        val added = after.maxBy { it.atMs }
        assertEquals(800f, added.priceEgp, 0f)
        assertEquals(800f / 21f, added.liters, 1e-3f)
        assertEquals(FuelGrade.G95, Refuel.gradeOf(prefs, added.id))
    }

    // PLAN §8 row 28: the phone's equalizer group, its switch, and the same panel as the car in a dialog.
    @Test fun phoneEqualizer() {
        show()
        compose.onNodeWithTag("hubset_eq_on").performScrollTo().performClick()
        compose.waitForIdle()
        assertEquals(false, dev.caraalink.hub.audio.eq.EqPrefs.read(prefs).on)
        compose.onNodeWithTag("hubset_eq_open").performScrollTo().performClick()
        compose.waitForIdle()
        compose.onNodeWithTag("eq_preset_quran").performClick()
        compose.waitForIdle()
        assertEquals("quran", dev.caraalink.hub.audio.eq.EqPrefs.read(prefs).preset)
        compose.onNodeWithTag("eq_panel").captureRoboImage("src/test/screenshots/ws4_phone_eq.png")
    }

    @Test fun phoneSettingsGolden() {
        show()
        compose.onRoot().captureRoboImage("src/test/screenshots/ws4_phone_settings.png")
    }
}
