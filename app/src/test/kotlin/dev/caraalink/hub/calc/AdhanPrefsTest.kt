package dev.caraalink.hub.calc

import dev.caraalink.hub.calc.AdhanPrefs.Voice
import dev.caraalink.hub.core.PrayerName
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AdhanPrefsTest {
    @Test fun defaults_menshawy_for_fajr_and_maghrib() {
        val v = AdhanPrefs.Values()
        assertEquals(Voice.MENSHAWY, v.voice(PrayerName.FAJR))
        assertEquals(Voice.REFAAT, v.voice(PrayerName.DHUHR))
        assertEquals(Voice.REFAAT, v.voice(PrayerName.ASR))
        assertEquals(Voice.MENSHAWY, v.voice(PrayerName.MAGHRIB))
        assertEquals(Voice.REFAAT, v.voice(PrayerName.ISHA))
        assertEquals(Voice.OFF, v.voice(PrayerName.SUNRISE))
        assertTrue(v.duaAfter)
        assertEquals("", v.fileFor(Voice.REFAAT))
    }

    @Test fun keys_and_values() {
        assertEquals("hub_adhan_fajr", AdhanPrefs.key(PrayerName.FAJR))
        assertEquals("hub_adhan_isha", AdhanPrefs.key(PrayerName.ISHA))
        assertEquals(Voice.BEEP, Voice.of("beep"))
        assertEquals(Voice.OFF, Voice.of(" off "))
        assertNull(Voice.of("abdelbasit"))
        assertTrue(Voice.REFAAT.recorded && Voice.MENSHAWY.recorded)
        assertFalse(Voice.BEEP.recorded || Voice.OFF.recorded)
        assertEquals("/a.mp3", AdhanPrefs.Values(fileMenshawy = "/a.mp3").fileFor(Voice.MENSHAWY))
    }
}
