package dev.caraalink.hub.messages

import dev.caraalink.hub.core.Msg

/**
 * A messaging notification reduced to plain values (no Android types), so parsing and the auto-reply rules
 * run in JVM tests with recorded fixtures. [MessageListenerTap] fills it from a StatusBarNotification.
 */
data class NotificationSnapshot(
    val key: String,
    val packageName: String,
    val postedAtMs: Long,
    val category: String?,
    val isGroupSummary: Boolean,
    val title: String?,
    val text: String?,
    val conversationTitle: String?,
    val isGroupConversation: Boolean,
    /** MessagingStyle lines, oldest first: sender (null = the phone's owner) and text. */
    val lines: List<Pair<String?, String>>,
    val hasReplyAction: Boolean,
)

/** Which app a message came from; [key] goes into [Msg.app]. */
enum class MessageApp(val key: String, val packages: Set<String>) {
    WHATSAPP("whatsapp", setOf("com.whatsapp", "com.whatsapp.w4b")),
    SMS("sms", setOf("com.google.android.apps.messaging", "com.samsung.android.messaging", "com.android.mms", "com.android.messaging")),
    TELEGRAM("telegram", setOf("org.telegram.messenger", "org.telegram.messenger.web")),
    CALL("call", setOf("com.google.android.dialer", "com.samsung.android.dialer", "com.android.dialer", "com.android.server.telecom")),
    ;

    companion object {
        fun of(pkg: String): MessageApp? = entries.firstOrNull { pkg in it.packages }
    }
}

/**
 * Turns a [NotificationSnapshot] into a [Msg], or null for anything that is not one new message from a person:
 * group summaries, "5 new messages" roll-ups, WhatsApp's "checking for messages", our own replies, empty text.
 */
object MessageParser {

    const val CATEGORY_MISSED_CALL = "missed_call"
    const val CATEGORY_CALL = "call"
    const val MISSED_CALL_TEXT = "مكالمة فايتة"

    private val countSuffix = Regex("""\s*[(（]\s*\d+\s*[^)）]*[)）]\s*$""")
    private val rollUp = Regex("""^\d+\s+(new\s+)?(messages?|رسائل|رسالة|رسايل)|^(new messages|checking for new messages|backup in progress)""", RegexOption.IGNORE_CASE)

    fun parse(n: NotificationSnapshot): Msg? {
        val app = MessageApp.of(n.packageName) ?: return null
        if (n.isGroupSummary) return null
        if (isMissedCall(n, app)) return missedCall(n)
        // A ringing or ongoing call, or any other dialer notification, is not a message.
        if (app == MessageApp.CALL || n.category == CATEGORY_CALL) return null

        val last = n.lines.lastOrNull()
        // The last line is ours (we just replied): nothing new to show.
        if (last != null && last.first == null) return null
        val text = (last?.second ?: n.text)?.trim().orEmpty()
        if (text.isEmpty() || rollUp.containsMatchIn(text)) return null

        val title = n.title?.trim().orEmpty()
        if (title.isEmpty() || title.equals("WhatsApp", ignoreCase = true) || title.equals("WhatsApp Business", ignoreCase = true)) return null
        val (sender, group) = senderOf(n, title, last?.first)
        return Msg(
            key = n.key, app = app.key, sender = sender, text = text, atMs = n.postedAtMs,
            group = group, canReply = n.hasReplyAction, autoReplied = false,
        )
    }

    /** "Family (3 messages): Ahmed" → ("Ahmed", group); "Ahmed (2 messages)" → ("Ahmed", not group). */
    private fun senderOf(n: NotificationSnapshot, title: String, lineSender: String?): Pair<String, Boolean> {
        // Older WhatsApp builds have no MessagingStyle and write a group as "Family (3 messages): Ahmed".
        val titleGroup = lineSender == null && title.contains(": ")
        val conversation = (n.conversationTitle ?: if (titleGroup) title.substringBefore(": ") else null)
            ?.let { countSuffix.replace(it, "").trim() }?.takeIf { it.isNotEmpty() }
        val group = n.isGroupConversation || titleGroup || (conversation != null && lineSender != null && conversation != lineSender)
        val sender = lineSender?.trim()?.takeIf { it.isNotEmpty() }
            ?: title.substringAfter(": ", title).let { countSuffix.replace(it, "") }.trim()
        val who = if (group && conversation != null && conversation != sender) "$sender في $conversation" else sender
        return who to group
    }

    private val missedWords = Regex("""missed\s+(voice\s+|video\s+)?call|مكالم[ةه]\s+(صوتي[ةه]\s+|فيديو\s+)?(فائت[ةه]|فايت[ةه]|لم يتم الرد)""", RegexOption.IGNORE_CASE)

    private fun isMissedCall(n: NotificationSnapshot, app: MessageApp): Boolean =
        n.category == CATEGORY_MISSED_CALL ||
            (app == MessageApp.WHATSAPP && missedWords.containsMatchIn(n.text.orEmpty()))

    private fun missedCall(n: NotificationSnapshot): Msg? {
        val title = n.title?.trim().orEmpty()
        // Dialers write "Missed call" as the title and the caller as the text; WhatsApp the other way round.
        val who = (if (missedWords.containsMatchIn(title)) n.text else title)?.let { countSuffix.replace(it, "") }?.trim()
        if (who.isNullOrEmpty()) return null
        return Msg(
            key = n.key, app = MessageApp.CALL.key, sender = who, text = MISSED_CALL_TEXT, atMs = n.postedAtMs,
            group = false, canReply = n.hasReplyAction, autoReplied = false,
        )
    }
}
