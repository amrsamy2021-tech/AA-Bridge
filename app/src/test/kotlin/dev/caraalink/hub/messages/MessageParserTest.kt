package dev.caraalink.hub.messages

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** Recorded shapes of WhatsApp, SMS and dialer notifications (fields as the listener sees them). */
class MessageParserTest {

    private fun n(
        pkg: String = "com.whatsapp", title: String? = "أحمد", text: String? = "انت فين؟",
        conversation: String? = null, group: Boolean = false, lines: List<Pair<String?, String>> = emptyList(),
        summary: Boolean = false, category: String? = "msg", reply: Boolean = true,
    ) = NotificationSnapshot("key", pkg, 1_000, category, summary, title, text, conversation, group, lines, reply)

    @Test fun whatsappOneToOne() {
        val m = MessageParser.parse(n(lines = listOf("أحمد" to "انت فين؟")))!!
        assertEquals("أحمد", m.sender); assertEquals("انت فين؟", m.text)
        assertEquals("whatsapp", m.app); assertEquals(false, m.group); assertEquals(true, m.canReply)
    }

    @Test fun whatsappGroupWithMessagingStyle() {
        val m = MessageParser.parse(n(title = "الشغل: كريم", conversation = "الشغل (3 رسائل)", group = true, lines = listOf("كريم" to "الاجتماع اتأجل")))!!
        assertEquals("كريم في الشغل", m.sender); assertEquals(true, m.group)
    }

    @Test fun oldWhatsappGroupTitle() {
        val m = MessageParser.parse(n(title = "Family (2 messages): Mona", text = "We're here"))!!
        assertEquals("Mona في Family", m.sender); assertEquals(true, m.group)
    }

    @Test fun countSuffixOnOneToOne() {
        assertEquals("Ahmed", MessageParser.parse(n(title = "Ahmed (2 messages)", text = "hi"))!!.sender)
    }

    @Test fun skipsSummariesRollUpsOwnRepliesAndCalls() {
        assertNull(MessageParser.parse(n(summary = true)))
        assertNull(MessageParser.parse(n(title = "WhatsApp", text = "5 new messages from 2 chats")))
        assertNull(MessageParser.parse(n(text = "Checking for new messages")))
        assertNull(MessageParser.parse(n(lines = listOf("أحمد" to "انت فين؟", null to "أنا سايق"))))
        assertNull(MessageParser.parse(n(category = "call", text = "Incoming voice call")))
        assertNull(MessageParser.parse(n(pkg = "com.spotify.music")))
        assertNull(MessageParser.parse(n(text = "  ")))
    }

    @Test fun sms() {
        val m = MessageParser.parse(n(pkg = "com.google.android.apps.messaging", title = "Vodafone", text = "رصيدك 10 جنيه"))!!
        assertEquals("sms", m.app); assertEquals("Vodafone", m.sender)
    }

    @Test fun missedCalls() {
        val dialer = MessageParser.parse(n(pkg = "com.google.android.dialer", title = "Missed call", text = "ماما", category = "missed_call", reply = false))!!
        assertEquals("ماما", dialer.sender); assertEquals(MessageParser.MISSED_CALL_TEXT, dialer.text); assertEquals("call", dialer.app)
        val wa = MessageParser.parse(n(title = "أحمد", text = "Missed voice call", category = "call"))!!
        assertEquals("أحمد", wa.sender); assertEquals(MessageParser.MISSED_CALL_TEXT, wa.text)
        assertNull(MessageParser.parse(n(pkg = "com.google.android.dialer", title = "Ongoing call", text = "ماما", category = "call")))
    }
}
