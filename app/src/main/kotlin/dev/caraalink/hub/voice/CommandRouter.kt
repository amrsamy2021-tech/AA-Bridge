package dev.caraalink.hub.voice

import dev.caraalink.hub.core.DriveSource
import dev.caraalink.hub.core.FuelFill
import dev.caraalink.hub.core.FuelRepo
import dev.caraalink.hub.core.Hazard
import dev.caraalink.hub.core.HazardKind
import dev.caraalink.hub.core.HazardRepo
import dev.caraalink.hub.core.HazardSource
import dev.caraalink.hub.core.HubScreen
import dev.caraalink.hub.core.MediaCmd
import dev.caraalink.hub.core.MediaSource
import dev.caraalink.hub.core.MessageSource
import dev.caraalink.hub.core.ParkingRepo
import dev.caraalink.hub.core.PrayerSource
import dev.caraalink.hub.core.RoadSource
import dev.caraalink.hub.guest.GuestPolicy
import dev.caraalink.hub.voice.VoiceOutcome.After
import dev.caraalink.hub.voice.VoiceOutcome.Say
import kotlinx.coroutines.flow.first
import java.time.Clock
import java.time.Duration
import java.time.ZonedDateTime
import java.util.Locale
import kotlin.math.roundToInt

/**
 * Carries out a [VoiceCommand] through the Hub's existing services only (FEATURES-v3 §4): no command has
 * its own storage or logic beyond wording the answer. Sending a message is always asked first.
 */
class CommandRouter(
    /** Read on every command, so the router can be built before every Hub service is installed. */
    private val servicesOf: () -> Services,
    private val actions: VoiceActions,
    private val clock: Clock = Clock.systemDefaultZone(),
) {

    /** The Hub services a command may use; [dev.caraalink.hub.core.HubServices] in the app, fakes in tests. */
    class Services(
        val drive: DriveSource, val media: MediaSource, val prayer: PrayerSource, val fuel: FuelRepo,
        val parking: ParkingRepo, val messages: MessageSource, val road: RoadSource, val hazards: HazardRepo,
    )

    constructor(services: Services, actions: VoiceActions, clock: Clock = Clock.systemDefaultZone()) :
        this({ services }, actions, clock)

    private val services: Services get() = servicesOf()

    suspend fun run(cmd: VoiceCommand): VoiceOutcome {
        val guest = actions.guestOn()
        return when (cmd) {
            VoiceCommand.GoHome -> goTo(VoiceActions.Place.HOME, "رايحين البيت.", "البيت")
            VoiceCommand.GoWork -> goTo(VoiceActions.Place.WORK, "رايحين الشغل.", "الشغل")
            is VoiceCommand.Navigate ->
                if (actions.navigate(cmd.query, cmd.nearby)) {
                    Say(if (cmd.nearby) "بدوّر على أقرب ${cmd.query}." else "رايحين ${cmd.query}.", After.AndroidAuto)
                } else Say(MAPS_FAILED)
            is VoiceCommand.LogFuel -> if (guest) locked() else logFuel(cmd)
            VoiceCommand.WhereParked -> whereParked()
            VoiceCommand.NextPrayer -> nextPrayer()
            VoiceCommand.ReadMessages -> if (guest) locked() else readMessages()
            is VoiceCommand.Reply -> if (guest) locked() else reply(cmd)
            VoiceCommand.SilenceMessages -> {
                actions.silenceMessagesUntilParked()
                Say("تمام، مش هقرا رسايل لحد ما توصل.")
            }
            VoiceCommand.MarkRadar -> markRadar()
            VoiceCommand.MarkBump -> markBump()
            is VoiceCommand.Theme -> {
                actions.setNight(cmd.night)
                Say(if (cmd.night) "حاضر، الشكل الليلي." else "حاضر، الشكل النهاري.")
            }
            is VoiceCommand.Media -> media(cmd.cmd)
            VoiceCommand.Adhkar -> Say("الأذكار.", After.Open(HubScreen.ADHKAR))
            is VoiceCommand.Open ->
                if (guest && !GuestPolicy.allows(cmd.screen)) locked() else Say("حاضر.", After.Open(cmd.screen))
            VoiceCommand.OpenAndroidAuto -> Say("أندرويد أوتو.", After.AndroidAuto)
            VoiceCommand.WhatTime -> Say("الساعة ${VoicePhrases.clock(now())}.")
            VoiceCommand.MySpeed -> mySpeed()
            VoiceCommand.GuestOn -> if (!actions.hasGuestPin()) Say("حط رقم سري للضيوف الأول من إعدادات الموبايل.") else {
                actions.setGuest(true)
                Say("وضع الضيوف اشتغل. الإعدادات والرسايل مقفولة.")
            }
            VoiceCommand.Call -> Say("المكالمات من أندرويد أوتو: دوس على زرار المايك بتاعه وقول «كلّم» واسم الشخص.")
            VoiceCommand.Help -> Say(VoicePhrases.HELP, After.Close)
            VoiceCommand.Yes, VoiceCommand.No -> Say("مفيش حاجة مستنية رد.")
            VoiceCommand.Cancel -> VoiceOutcome.Quiet
            is VoiceCommand.Unknown ->
                if (cmd.heard.isBlank()) Say(VoicePhrases.NOT_HEARD)
                else Say("مفهمتش «${cmd.heard}». قول «بتعمل إيه» عشان تعرف الأوامر.")
        }
    }

    private fun now(): ZonedDateTime = ZonedDateTime.now(clock)

    private fun locked() = Say("دي مقفولة في وضع الضيوف.")

    private fun goTo(place: VoiceActions.Place, ok: String, name: String): Say {
        val address = actions.place(place)
            ?: return Say("لسه معرفش $name فين. اكتب العنوان في إعدادات الموبايل، جزء المساعد الصوتي.")
        return if (actions.navigate(address, nearby = false)) Say(ok, After.AndroidAuto) else Say(MAPS_FAILED)
    }

    private suspend fun logFuel(cmd: VoiceCommand.LogFuel): Say {
        val price = actions.fuelPricePerL().toDouble().takeIf { it > 0 } ?: return Say("حط سعر اللتر الأول من الإعدادات.")
        val (egp, litres) = when {
            cmd.egp != null -> cmd.egp to cmd.egp / price
            cmd.liters != null -> cmd.liters * price to cmd.liters
            else -> return Say("قولي المبلغ، مثلاً: سجّل بنزين بخمسمية.", After.Open(HubScreen.FUEL))
        }
        if (egp !in MIN_EGP..MAX_EGP) return Say("المبلغ ده غريب، قوله تاني.")
        val at = clock.millis()
        services.fuel.add(FuelFill(at, at, litres.toFloat(), egp.toFloat(), odometerKm = null, full = false))
        return Say("سجّلت بنزين بـ${VoicePhrases.money(egp)}، حوالي ${VoicePhrases.litres(litres)}.")
    }

    private suspend fun whereParked(): Say {
        val spot = services.parking.last.first() ?: return Say("مفيش مكان ركنة متسجّل.")
        val ago = Duration.ofMillis(clock.millis() - spot.atMs).toMinutes()
        val where = spot.label?.takeIf { it.isNotBlank() }?.let { " عند $it" }.orEmpty()
        return Say("ركنت من ${VoicePhrases.duration(ago)}$where.", After.Open(HubScreen.PARKED))
    }

    private fun nextPrayer(): Say {
        val next = services.prayer.next.value ?: return Say("مواعيد الصلاة لسه مش جاهزة، محتاج مكانك.")
        val left = Duration.between(now(), next.at).toMinutes().coerceAtLeast(0)
        return Say(
            "${VoicePhrases.prayer(next.name)} الساعة ${VoicePhrases.clock(next.at.withZoneSameInstant(clock.zone))}، فاضل ${VoicePhrases.duration(left)}.",
            After.Open(HubScreen.PRAYER),
        )
    }

    private fun readMessages(): Say {
        val inbox = services.messages.inbox.value
        if (inbox.isEmpty()) return Say("مفيش رسايل جديدة.")
        val said = inbox.take(READ_MAX).joinToString(" ") { "${it.sender} بيقول: ${it.text.trim().trimEnd('.', '؟', '?')}." }
        val more = (inbox.size - READ_MAX).takeIf { it > 0 }?.let { " وفيه $it كمان." }.orEmpty()
        return Say(said + more, After.Open(HubScreen.MESSAGES))
    }

    private fun reply(cmd: VoiceCommand.Reply): VoiceOutcome {
        val to = services.messages.inbox.value.firstOrNull { it.canReply }
            ?: return Say("مفيش رسالة أقدر أرد عليها.")
        val text = if (cmd.location) {
            val d = services.drive.state.value
            if (d.lat == null || d.lon == null) return Say("مش لاقي مكانك دلوقتي، استنى الـ GPS.")
            "مكاني دلوقتي: https://maps.google.com/?q=%.6f,%.6f".format(Locale.US, d.lat, d.lon)
        } else cmd.text ?: return Say("ترد تقول إيه؟ قول مثلاً: رد بأنا سايق.")
        val shown = if (cmd.location) "مكانك" else "«$text»"
        return VoiceOutcome.Ask("أبعت لـ${to.sender} $shown؟") {
            if (services.messages.reply(to.key, text)) Say("اتبعتت لـ${to.sender}.") else Say("مقدرتش أبعت، الرسالة اتشالت من الموبايل.")
        }
    }

    private suspend fun markRadar(): Say =
        if (services.road.addCameraHere() != null) Say("سجّلت رادار هنا.") else Say(NO_FIX)

    private suspend fun markBump(): Say {
        val d = services.drive.state.value
        val lat = d.lat ?: return Say(NO_FIX)
        val lon = d.lon ?: return Say(NO_FIX)
        services.hazards.upsert(
            Hazard(
                id = 0, kind = HazardKind.BUMP, source = HazardSource.USER, lat = lat, lon = lon, bearingDeg = d.bearing,
                limitKmh = null, confirmations = 1, createdMs = clock.millis(), note = null,
            ),
        )
        return Say("سجّلت مطب هنا.")
    }

    private fun media(cmd: MediaCmd): Say {
        if (services.media.nowPlaying.value == null) return Say("مفيش حاجة شغالة على الموبايل.")
        services.media.send(cmd)
        return Say(
            when (cmd) {
                MediaCmd.NEXT -> "اللي بعده."
                MediaCmd.PREVIOUS -> "اللي قبله."
                MediaCmd.PLAY_PAUSE -> "حاضر."
            },
        )
    }

    private fun mySpeed(): Say {
        val d = services.drive.state.value
        return if (!d.hasFix) Say(NO_FIX) else Say("سرعتك ${d.speedKmh.roundToInt()} كيلو.")
    }

    private companion object {
        const val READ_MAX = 3
        const val MIN_EGP = 10.0
        const val MAX_EGP = 5000.0
        const val NO_FIX = "مفيش GPS دلوقتي، جرّب كمان شوية."
        const val MAPS_FAILED = "مقدرتش أفتح خرائط جوجل على الموبايل."
    }
}
