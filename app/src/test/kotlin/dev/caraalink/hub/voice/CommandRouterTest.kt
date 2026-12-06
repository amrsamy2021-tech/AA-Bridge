package dev.caraalink.hub.voice

import dev.caraalink.hub.core.DriveState
import dev.caraalink.hub.core.HazardKind
import dev.caraalink.hub.core.HazardSource
import dev.caraalink.hub.core.HubScreen
import dev.caraalink.hub.core.MediaCmd
import dev.caraalink.hub.core.Msg
import dev.caraalink.hub.core.fakes.HubFakes
import dev.caraalink.hub.voice.VoiceOutcome.After
import dev.caraalink.hub.voice.VoiceOutcome.Say
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class CommandRouterTest {

    private val fakes = HubFakes.fixed()
    private val actions = FakeVoiceActions()
    private val router = CommandRouter(
        CommandRouter.Services(
            fakes.drive, fakes.media, fakes.prayer, fakes.fuel, fakes.parking, fakes.messages, fakes.road, fakes.hazards,
        ),
        actions, fakes.clock,
    )

    private suspend fun say(cmd: VoiceCommand) = router.run(cmd) as Say

    @Test fun goHomeNeedsTheSavedAddress() = runTest {
        assertTrue(say(VoiceCommand.GoHome).text.contains("إعدادات"))
        actions.home = "التجمع الخامس"
        assertEquals(Say("رايحين البيت.", After.AndroidAuto), say(VoiceCommand.GoHome))
        assertEquals("التجمع الخامس" to false, actions.navigated.last())
    }

    @Test fun nearbySearch() = runTest {
        assertEquals(After.AndroidAuto, say(VoiceCommand.Navigate("بنزينة", nearby = true)).then)
        assertEquals("بنزينة" to true, actions.navigated.last())
    }

    @Test fun logsFuelByMoneyAndByLitres() = runTest {
        actions.price = 20f
        assertEquals("سجّلت بنزين بـ500 جنيه، حوالي 25 لتر.", say(VoiceCommand.LogFuel(500.0, null)).text)
        val fill = fakes.fuel.fills.first().first()
        assertEquals(500f, fill.priceEgp, 0f)
        assertEquals(25f, fill.liters, 0.01f)
        say(VoiceCommand.LogFuel(null, 10.0))
        assertEquals(200f, fakes.fuel.fills.first().first().priceEgp, 0f)
        assertEquals(After.Open(HubScreen.FUEL), say(VoiceCommand.LogFuel(null, null)).then)
        assertTrue(say(VoiceCommand.LogFuel(99_999.0, null)).text.contains("غريب"))
    }

    @Test fun whereParkedAndNextPrayer() = runTest {
        assertEquals(Say("ركنت من ساعة عند شارع التسعين.", After.Open(HubScreen.PARKED)), say(VoiceCommand.WhereParked))
        // Sample time 16:34, Maghrib 16:57.
        assertEquals(Say("المغرب الساعة 4:57، فاضل 23 دقيقة.", After.Open(HubScreen.PRAYER)), say(VoiceCommand.NextPrayer))
    }

    @Test fun replyIsAskedFirstThenSent() = runTest {
        fakes.messages.list.value = listOf(Msg("k1", "whatsapp", "أحمد", "انت فين؟", 0, group = false, canReply = true, autoReplied = false))
        val ask = router.run(VoiceCommand.Reply("أنا سايق")) as VoiceOutcome.Ask
        assertEquals("أبعت لـأحمد «أنا سايق»؟", ask.question)
        assertEquals("اتبعتت لـأحمد.", ask.onYes().text)
    }

    @Test fun replyWithLocationNeedsAFix() = runTest {
        fakes.messages.list.value = listOf(Msg("k1", "whatsapp", "أحمد", "انت فين؟", 0, false, true, false))
        fakes.drive.set(DriveState(hasFix = false))
        assertTrue(say(VoiceCommand.Reply(null, location = true)).text.contains("GPS"))
        fakes.drive.set(DriveState(hasFix = true, lat = 30.1, lon = 31.2))
        val ask = router.run(VoiceCommand.Reply(null, location = true)) as VoiceOutcome.Ask
        assertEquals("أبعت لـأحمد مكانك؟", ask.question)
    }

    @Test fun readsAtMostThreeMessages() = runTest {
        fakes.messages.list.value = (1..5).map { Msg("k$it", "whatsapp", "شخص $it", "رسالة $it", 0, false, true, false) }
        val s = say(VoiceCommand.ReadMessages)
        assertTrue(s.text.startsWith("شخص 1 بيقول: رسالة 1."))
        assertTrue(s.text.endsWith("وفيه 2 كمان."))
        assertEquals(After.Open(HubScreen.MESSAGES), s.then)
        fakes.messages.list.value = emptyList()
        assertEquals("مفيش رسايل جديدة.", say(VoiceCommand.ReadMessages).text)
    }

    @Test fun bumpIsSavedAsAUserHazard() = runTest {
        fakes.drive.set(DriveState(hasFix = true, lat = 30.0, lon = 31.0, bearing = 90f))
        assertEquals("سجّلت مطب هنا.", say(VoiceCommand.MarkBump).text)
        val h = fakes.hazards.all.first().single()
        assertEquals(HazardKind.BUMP, h.kind)
        assertEquals(HazardSource.USER, h.source)
        assertEquals(90f, h.bearingDeg)
    }

    @Test fun guestModeLocksPrivateCommands() = runTest {
        actions.guestMode = true
        assertTrue(say(VoiceCommand.ReadMessages).text.contains("الضيوف"))
        assertTrue(say(VoiceCommand.Open(HubScreen.TRIPS)).text.contains("الضيوف"))
        assertEquals(After.Open(HubScreen.SPEEDO), say(VoiceCommand.Open(HubScreen.SPEEDO)).then)
    }

    @Test fun themeAndMedia() = runTest {
        say(VoiceCommand.Theme(night = true))
        assertEquals(true, actions.night)
        say(VoiceCommand.Media(MediaCmd.NEXT))
        assertFalse(actions.guestMode)
    }

    @Test fun guestModeNeedsAPin() = runTest {
        actions.pin = false
        assertTrue(say(VoiceCommand.GuestOn).text.contains("رقم سري"))
        assertFalse(actions.guestMode)
        actions.pin = true
        say(VoiceCommand.GuestOn)
        assertTrue(actions.guestMode)
    }

    @Test fun cancelIsQuiet() = runTest {
        assertEquals(VoiceOutcome.Quiet, router.run(VoiceCommand.Cancel))
    }
}

/** Records what the router asked the app to do. */
class FakeVoiceActions : VoiceActions {
    var home: String? = null
    var work: String? = null
    var price = 19.25f
    var guestMode = false
    var night: Boolean? = null
    var silenced = false
    var mapsWorks = true
    val navigated = mutableListOf<Pair<String, Boolean>>()

    override fun place(kind: VoiceActions.Place) = if (kind == VoiceActions.Place.HOME) home else work
    override fun navigate(query: String, nearby: Boolean): Boolean { navigated += query to nearby; return mapsWorks }
    override fun fuelPricePerL() = price
    override fun setNight(night: Boolean) { this.night = night }
    var pin = true
    override fun guestOn() = guestMode
    override fun hasGuestPin() = pin
    override fun setGuest(on: Boolean) { guestMode = on }
    override fun silenceMessagesUntilParked() { silenced = true }
}
