package dev.caraalink.hub.media

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test
import java.io.InputStreamReader
import java.util.Properties

/** U-NV-1: Google Maps navigation notifications (fixtures/nav, Arabic and English) to NavStep; unknown → null. */
class MapsNavParserTest {

    private fun fixture(name: String): Properties = Properties().apply {
        val stream = requireNotNull(MapsNavParserTest::class.java.classLoader!!.getResourceAsStream("fixtures/nav/$name.properties")) { name }
        InputStreamReader(stream, Charsets.UTF_8).use { load(it) }
    }

    private fun fieldsOf(p: Properties) = NotificationFields(
        packageName = p.getProperty("package"),
        ongoing = p.getProperty("ongoing").toBoolean(),
        category = p.getProperty("category"),
        title = p.getProperty("title"),
        text = p.getProperty("text"),
        subText = p.getProperty("subText"),
    )

    private fun check(name: String) {
        val p = fixture(name)
        val step = MapsNavParser.parse(fieldsOf(p))
        if (p.getProperty("expect.null").toBoolean()) {
            assertNull(name, step)
            return
        }
        assertNotNull(name, step)
        step!!
        assertEquals(name, p.getProperty("expect.distance").ifEmpty { null }, step.distance)
        assertEquals(name, p.getProperty("expect.instruction"), step.instruction)
        assertEquals(name, p.getProperty("expect.street").ifEmpty { null }, step.street)
        assertEquals(name, p.getProperty("expect.eta").ifEmpty { null }, step.eta)
        assertEquals(name, p.getProperty("expect.remainingKm", "").ifEmpty { null }?.toFloat(), step.remainingKm)
    }

    @Test fun englishTurn() = check("en_turn_right")
    @Test fun arabicTurn() = check("ar_turn_right")
    @Test fun distanceAndInstructionInTitle() = check("en_lockscreen_oneliner")
    @Test fun arabicStartWithoutDistance() = check("ar_head_no_distance")
    @Test fun locationSharingIsNotATurn() = check("en_location_sharing")

    @Test
    fun otherAppsAndDismissableNotificationsAreIgnored() {
        val turn = fieldsOf(fixture("en_turn_right"))
        assertNull(MapsNavParser.parse(turn.copy(packageName = "com.waze")))
        assertNull(MapsNavParser.parse(turn.copy(ongoing = false)))
    }

    @Test
    fun unknownShapesGiveNullNeverCrash() {
        val base = NotificationFields(MapsNavParser.MAPS_PACKAGE, ongoing = true)
        assertNull(MapsNavParser.parse(base))
        assertNull(MapsNavParser.parse(base.copy(title = "")))
        assertNull(MapsNavParser.parse(base.copy(title = "300 m")))
        assertNull(MapsNavParser.parse(base.copy(title = "Rerouting…")))
        assertNull(MapsNavParser.parse(base.copy(title = "300 m", text = "   ")))
        assertNull(MapsNavParser.parse(base.copy(title = "‏", text = "‎")))
        assertNull(MapsNavParser.parse(base.copy(title = "300 m –  ")))
    }

    @Test
    fun remainingKmIsTheDistanceOnTheTripLine() {
        assertEquals(3.2f, MapsNavParser.remainingKmOf("8 min · 3.2 km · 9:31 PM"))
        assertEquals(212f, MapsNavParser.remainingKmOf("2 hr 41 min · 212 km · 12:41 PM"))
        assertEquals(14f, MapsNavParser.remainingKmOf("٢٢ د · ١٤ كم · ٩:٣١ م"))
        assertEquals(3.2f, MapsNavParser.remainingKmOf("٨ دقائق · ٣٫٢ كم · ٩:٣١ م"))
        assertEquals(0.65f, MapsNavParser.remainingKmOf("3 min · 650 m · 21:31")!!, 1e-6f)
        assertEquals(1234f, MapsNavParser.remainingKmOf("14 hr · 1,234 km · 21:31"))
        assertEquals(16.09f, MapsNavParser.remainingKmOf("12 min · 10 mi · 9:31 PM")!!, 0.01f)
        assertNull(MapsNavParser.remainingKmOf("8 min · 9:31 PM"))
        assertNull(MapsNavParser.remainingKmOf(null))
    }

    @Test
    fun etaIsTheClockOnTheTripLine() {
        assertEquals("9:31 PM", MapsNavParser.etaOf("8 min · 3.2 km · 9:31 PM"))
        assertEquals("21:31", MapsNavParser.etaOf("1 hr 8 min · 112 km · 21:31 ETA"))
        assertNull(MapsNavParser.etaOf("8 min · 3.2 km"))
        assertNull(MapsNavParser.etaOf(null))
    }
}
