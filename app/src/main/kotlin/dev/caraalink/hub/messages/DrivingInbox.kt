package dev.caraalink.hub.messages

import dev.caraalink.hub.core.DriveState
import dev.caraalink.hub.core.Msg
import dev.caraalink.hub.voice.ArabicText

/**
 * Driving mode rules (FEATURES-v3 F12), pure so U-MS-1 tests them with a fake clock:
 * auto-reply only while moving, at most once per contact every 30 minutes, never to groups or calls without a
 * reply action, and only to the allow list when one is set. Keeps the inbox of what came in while driving.
 */
class DrivingInbox(private val maxSize: Int = 30) {

    data class Settings(
        val autoReplyOn: Boolean,
        val autoReplyText: String,
        /** Comma-separated names; empty = everyone (groups still skipped). */
        val allow: String,
    )

    /** What the listener should do with one parsed message. */
    data class Decision(val keep: Boolean, val autoReply: String?)

    private val list = ArrayList<Msg>()
    private val lastReplyMs = HashMap<String, Long>()

    val inbox: List<Msg> get() = list.toList()

    /**
     * Records [msg] (newest first, one row per notification key) and decides on an auto-reply.
     * [driving] = the car is moving or only briefly stopped; outside that nothing is kept.
     */
    fun onMessage(msg: Msg, driving: Boolean, nowMs: Long, s: Settings): Decision {
        if (!driving) return Decision(keep = false, autoReply = null)
        val reply = if (shouldAutoReply(msg, nowMs, s)) {
            lastReplyMs[contactOf(msg)] = nowMs
            s.autoReplyText.ifBlank { DEFAULT_REPLY }
        } else null
        val kept = msg.copy(autoReplied = reply != null || list.firstOrNull { it.key == msg.key }?.autoReplied == true)
        list.removeAll { it.key == msg.key }
        list.add(0, kept)
        while (list.size > maxSize) list.removeAt(list.lastIndex)
        return Decision(keep = true, autoReply = reply)
    }

    /** The auto-reply was not delivered (the action was gone): allow another try on the next message. */
    fun replyFailed(msg: Msg) {
        lastReplyMs.remove(contactOf(msg))
        list.replaceAll { if (it.key == msg.key) it.copy(autoReplied = false) else it }
    }

    fun remove(key: String) { list.removeAll { it.key == key } }

    fun clear() { list.clear() }

    private fun shouldAutoReply(msg: Msg, nowMs: Long, s: Settings): Boolean {
        if (!s.autoReplyOn || msg.group || !msg.canReply) return false
        if (!allowed(msg.sender, s.allow)) return false
        val last = lastReplyMs[contactOf(msg)] ?: return true
        return nowMs - last >= ONCE_PER_MS
    }

    private fun contactOf(msg: Msg) = msg.app + "|" + ArabicText.fold(msg.sender)

    companion object {
        const val ONCE_PER_MS = 30 * 60_000L
        const val DEFAULT_REPLY = "أنا سايق دلوقتي، هكلمك أول ما أوصل."

        /** True when [allowCsv] is empty or any name in it is part of [sender] (spelling folded). */
        fun allowed(sender: String, allowCsv: String): Boolean {
            val names = allowCsv.split(',', '،').map { ArabicText.fold(it) }.filter { it.isNotEmpty() }
            if (names.isEmpty()) return true
            val who = ArabicText.fold(sender)
            return names.any { who.contains(it) }
        }
    }
}

/**
 * "Driving" for messages: moving now, or stopped for under [GRACE_MS] (a red light or a queue is still driving).
 * Pure; reads only the drive contract.
 */
object DrivingWindow {
    const val GRACE_MS = 5 * 60_000L

    fun isDriving(state: DriveState, nowMs: Long): Boolean =
        state.moving || state.parkedSinceMs?.let { nowMs - it < GRACE_MS } == true
}
