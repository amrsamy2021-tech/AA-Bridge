package dev.caraalink.hub.ui.ws4

import android.app.Application
import android.content.Context
import android.net.Uri
import androidx.preference.PreferenceManager
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import dev.caraalink.hub.core.FuelFill
import dev.caraalink.hub.core.HubSettings
import dev.caraalink.hub.ui.fuel.FuelGrade
import dev.caraalink.hub.ui.fuel.Refuel
import dev.caraalink.hub.ui.speedo.SpeedoStyle
import dev.caraalink.hub.core.ParkingSpot
import dev.caraalink.hub.ui.parked.ParkedNotifier
import dev.caraalink.hub.ui.phone.HubPhoneKeys
import dev.caraalink.hub.ui.phone.HubSettingsStore
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.Shadows.shadowOf
import java.io.ByteArrayInputStream
import java.io.File

/** Settings persistence: what the phone writes, HubSettings.read() (the car side) reads back. */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [34], application = Application::class)
class HubSettingsStoreTest {

    private val context: Context = ApplicationProvider.getApplicationContext()
    private val prefs = PreferenceManager.getDefaultSharedPreferences(context)
    private lateinit var store: HubSettingsStore

    @Before fun clean() {
        prefs.edit().clear().commit()
        store = HubSettingsStore(prefs)
    }

    @Test fun defaultsWhenNothingWritten() {
        assertEquals(HubSettings.Values(), store.read())
        assertTrue(store.duaVoice())
        assertEquals(HubPhoneKeys.DUA_SOURCE_BUNDLED, store.duaSource())
        assertEquals("", store.welcomeLogo())
    }

    @Test fun everyHubSettingRoundTrips() {
        store.setEnabled(false)
        store.setTheme(2)
        store.setOwnerName("  عمرو  ")
        store.setSpeedLimit(110)
        store.setAlertSound(false)
        store.setAaLayout(HubSettings.AaLayout.SPLIT)
        store.setAdhan(true)
        store.setHijriOffset(-1)
        store.setFuelPrice(19.25f)

        // A fresh reader of the same prefs (as the car side would be).
        val v = HubSettings.read(PreferenceManager.getDefaultSharedPreferences(context))
        assertFalse(v.hubEnabled)
        assertEquals(2, v.theme)
        assertEquals("عمرو", v.ownerName)
        assertEquals(110, v.speedLimitKmh)
        assertFalse(v.speedAlertSound)
        assertEquals(HubSettings.AaLayout.SPLIT, v.aaLayout)
        assertTrue(v.adhanEnabled)
        assertEquals(-1, v.hijriOffsetDays)
        assertEquals(19.25f, v.fuelPriceEgpPerL, 0f)
        assertTrue(v.videoParkedOnly)
    }

    @Test fun numbersStoredAsStringsLikeV13() {
        store.setSpeedLimit(95)
        store.setFuelPrice(17.5f)
        assertEquals("95", prefs.getString(HubSettings.SPEED_LIMIT_KMH, null))
        assertEquals("17.50", prefs.getString(HubSettings.FUEL_PRICE_EGP_PER_L, null))
    }

    @Test fun valuesAreClamped() {
        store.setSpeedLimit(5); assertEquals(20, store.read().speedLimitKmh)
        store.setSpeedLimit(999); assertEquals(220, store.read().speedLimitKmh)
        store.setHijriOffset(7); assertEquals(2, store.read().hijriOffsetDays)
        store.setTheme(9); assertEquals(2, store.read().theme)
        store.setOwnerName("x".repeat(80)); assertEquals(HubSettingsStore.MAX_NAME, store.read().ownerName.length)
    }

    @Test fun duaSourceAndPictureKeys() {
        store.setDuaVoice(false)
        assertFalse(store.duaVoice())
        store.setDuaFile("/data/x/hub/dua_audio")
        assertEquals("file:/data/x/hub/dua_audio", prefs.getString("hub_dua_source", null))
        assertEquals("/data/x/hub/dua_audio", store.duaFile())
        store.setDuaTts()
        assertEquals("tts", prefs.getString("hub_dua_source", null))
        assertNull(store.duaFile())
        store.setDuaBundled()
        assertEquals("bundled", prefs.getString("hub_dua_source", null))
        assertNull(store.duaFile())

        store.setWelcomeLogo("/p/logo"); assertEquals("/p/logo", prefs.getString("hub_welcome_logo", null))
        store.setWelcomeLogo(null); assertEquals("", store.welcomeLogo())
        store.setWaitingPhoto("/p/photo"); assertEquals("/p/photo", store.waitingPhoto())
    }

    @Test fun fuelGradePricesAndGradePerFill() {
        assertEquals(19.25f, store.fuelPrice(FuelGrade.G92), 0f)
        assertEquals(21.00f, store.fuelPrice(FuelGrade.G95), 0f)
        store.setFuelPrice(FuelGrade.G95, 22.1f)
        assertEquals("22.00", prefs.getString("hub_fuel_price_95", null)) // 0.25 steps
        store.setFuelPrice(FuelGrade.G92, 19.5f)
        // 92 is the default grade, so its price also feeds trip cost.
        assertEquals(19.5f, store.read().fuelPriceEgpPerL, 0f)

        Refuel.remember(prefs, 42L, FuelGrade.G95)
        assertEquals(FuelGrade.G95, Refuel.gradeOf(prefs, 42L))
        assertEquals(FuelGrade.G95, Refuel.lastGrade(prefs))
        assertEquals(22f, store.read().fuelPriceEgpPerL, 0f)
        val d = Refuel.newDraft(prefs)
        assertEquals(FuelGrade.G95, d.grade); assertEquals(22f, d.pricePerL, 0f); assertEquals(500f, d.amount, 0f)

        val e = Refuel.editDraft(prefs, FuelFill(42L, 42L, 20f, 440f, 1000f, true))
        assertEquals(22f, e.pricePerL, 1e-4f); assertEquals(440f, e.amount, 0f); assertEquals(42L, e.id)
        assertTrue(e.full)
    }

    @Test fun speedoStyleKey() {
        assertEquals(SpeedoStyle.COCKPIT, store.speedoStyle())
        store.setSpeedoStyle(SpeedoStyle.HUD)
        assertEquals("hud", prefs.getString("hub_speedo_style", null))
        assertEquals(SpeedoStyle.HUD, store.speedoStyle())
        assertEquals(0.75f, store.gaugeNightDim(), 0f)
        store.setGaugeNightDim(0.9f)
        assertEquals(0.9f, prefs.getFloat("hub_gauge_night_dim", 0f), 1e-6f)
        store.setGaugeNightDim(0f)
        assertEquals(0.4f, store.gaugeNightDim(), 0f)
    }

    @Test fun adhanPerPrayerKeys() {
        assertEquals(HubPhoneKeys.ADHAN_MENSHAWY, store.adhanVoice("fajr"))
        assertEquals(HubPhoneKeys.ADHAN_REFAAT, store.adhanVoice("dhuhr"))
        assertEquals(HubPhoneKeys.ADHAN_REFAAT, store.adhanVoice("asr"))
        assertEquals(HubPhoneKeys.ADHAN_MENSHAWY, store.adhanVoice("maghrib"))
        assertEquals(HubPhoneKeys.ADHAN_REFAAT, store.adhanVoice("isha"))
        assertTrue(store.adhanDuaAfter())
        assertEquals("", store.adhanFile(HubPhoneKeys.ADHAN_FILE_REFAAT))

        store.setAdhanVoice("asr", HubPhoneKeys.ADHAN_BEEP)
        store.setAdhanVoice("fajr", HubPhoneKeys.ADHAN_OFF)
        store.setAdhanDuaAfter(false)
        store.setAdhanFile(HubPhoneKeys.ADHAN_FILE_MENSHAWY, "/data/x/files/hub/adhan_menshawy")
        // Exact strings WS2 reads.
        assertEquals("beep", prefs.getString("hub_adhan_asr", null))
        assertEquals("off", prefs.getString("hub_adhan_fajr", null))
        assertFalse(prefs.getBoolean("hub_adhan_dua_after", true))
        assertEquals("/data/x/files/hub/adhan_menshawy", prefs.getString("hub_adhan_file_menshawy", null))
        store.setAdhanFile(HubPhoneKeys.ADHAN_FILE_MENSHAWY, null)
        assertEquals("", prefs.getString("hub_adhan_file_menshawy", null))

        prefs.edit().putString("hub_adhan_isha", "garbage").commit()
        assertEquals(HubPhoneKeys.ADHAN_REFAAT, store.adhanVoice("isha"))
    }

    @Test fun welcomeCarAndDuaTrim() {
        assertEquals("", store.welcomeCar())
        store.setWelcomeCar("/f/hub/welcome_car.mp4")
        assertEquals("/f/hub/welcome_car.mp4", prefs.getString("hub_welcome_car", null))
        assertEquals(0L, store.duaTrimStartMs()); assertEquals(0L, store.duaTrimEndMs())
        store.setDuaTrim(1_500, 9_000)
        assertEquals(1_500L, prefs.getLong("hub_dua_trim_start", -1)); assertEquals(9_000L, prefs.getLong("hub_dua_trim_end", -1))
        store.setDuaTrim(5_000, 4_000) // end before start: to the end of the file
        assertEquals(5_000L, store.duaTrimStartMs()); assertEquals(0L, store.duaTrimEndMs())
        store.setDuaTrim(-3, 0)
        assertEquals(0L, store.duaTrimStartMs())
    }

    @Test fun copyInPutsFileUnderFilesDirHub() {
        val uri = Uri.parse("content://media/picked/1")
        shadowOf(context.contentResolver).registerInputStream(uri, ByteArrayInputStream(byteArrayOf(1, 2, 3, 4)))
        val path = HubSettingsStore.copyIn(context, uri, HubPhoneKeys.FILE_WELCOME_LOGO)!!
        assertEquals(File(File(context.filesDir, "hub"), "welcome_logo").absolutePath, path)
        assertEquals(4, File(path).length().toInt())
        HubSettingsStore.deleteCopy(context, HubPhoneKeys.FILE_WELCOME_LOGO)
        assertFalse(File(path).exists())
    }

    @Test fun parkedNotificationOpensMapsAtTheSpot() {
        val uri = ParkedNotifier.mapsUri(ParkingSpot(30.0444, 31.2357, 0, "شارع التسعين"))
        assertEquals("geo", uri.scheme)
        assertTrue(uri.toString().startsWith("geo:30.044400,31.235700?q="))
        assertTrue(Uri.decode(uri.toString()).contains("(شارع التسعين)"))
    }
}
