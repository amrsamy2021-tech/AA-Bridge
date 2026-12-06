package dev.caraalink.hub.ui.ws8

import dev.caraalink.hub.core.Msg
import dev.caraalink.hub.core.fakes.HubFakes
import dev.caraalink.hub.messages.MessageParser

/** The driving-mode sample from mockup 13, timed against [HubFakes.SAMPLE_TIME]. */
object Ws8Samples {
    fun inbox(fakes: HubFakes): List<Msg> {
        val now = fakes.clock.millis()
        return listOf(
            Msg("k3", "whatsapp", "أحمد", "انت فين؟ احنا مستنيينك", now - 60_000, group = false, canReply = true, autoReplied = true),
            Msg("k2", "whatsapp", "كريم في الشغل", "3 رسايل في جروب الفريق", now - 10 * 60_000, group = true, canReply = true, autoReplied = false),
            Msg("k1", "call", "ماما", MessageParser.MISSED_CALL_TEXT, now - 21 * 60_000, group = false, canReply = false, autoReplied = false),
        )
    }
}
