package dev.caraalink.hub.messages

import dev.caraalink.hub.core.DriveState
import dev.caraalink.hub.core.Msg
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** U-MS-1: once per contact per 30 min, groups skipped, only while driving, allow list. */
class DrivingInboxTest {

    private val on = DrivingInbox.Settings(autoReplyOn = true, autoReplyText = "", allow = "")
    private fun msg(key: String, sender: String = "أحمد", group: Boolean = false, canReply: Boolean = true) =
        Msg(key, "whatsapp", sender, "انت فين؟", 0, group, canReply, false)

    @Test fun oncePerContactPerThirtyMinutes() {
        val box = DrivingInbox()
        assertEquals(DrivingInbox.DEFAULT_REPLY, box.onMessage(msg("1"), true, 0, on).autoReply)
        assertNull(box.onMessage(msg("2"), true, 29 * 60_000L, on).autoReply)
        assertEquals(DrivingInbox.DEFAULT_REPLY, box.onMessage(msg("3"), true, 30 * 60_000L, on).autoReply)
        // Spelling variants of the same name are the same contact.
        assertNull(box.onMessage(msg("4", sender = "أحمد"), true, 31 * 60_000L, on).autoReply)
        assertEquals("انا مشغول", box.onMessage(msg("5", sender = "منى"), true, 31 * 60_000L, on.copy(autoReplyText = "انا مشغول")).autoReply)
    }

    @Test fun groupsAndUnrepliableAreSkippedButKept() {
        val box = DrivingInbox()
        val d = box.onMessage(msg("g", group = true), true, 0, on)
        assertTrue(d.keep); assertNull(d.autoReply)
        assertNull(box.onMessage(msg("c", canReply = false), true, 0, on).autoReply)
        assertEquals(2, box.inbox.size)
    }

    @Test fun onlyWhileDriving() {
        val box = DrivingInbox()
        val d = box.onMessage(msg("1"), driving = false, nowMs = 0, s = on)
        assertFalse(d.keep); assertNull(d.autoReply); assertTrue(box.inbox.isEmpty())
    }

    @Test fun offMeansNoReply() {
        assertNull(DrivingInbox().onMessage(msg("1"), true, 0, on.copy(autoReplyOn = false)).autoReply)
    }

    @Test fun allowList() {
        assertTrue(DrivingInbox.allowed("ماما", ""))
        assertTrue(DrivingInbox.allowed("أحمد علي", "احمد, ماما"))
        assertFalse(DrivingInbox.allowed("كريم", "احمد، ماما"))
        val box = DrivingInbox()
        assertNull(box.onMessage(msg("1", sender = "كريم"), true, 0, on.copy(allow = "ماما")).autoReply)
    }

    @Test fun newestFirstOneRowPerKeyAndCapped() {
        val box = DrivingInbox(maxSize = 3)
        (1..5).forEach { box.onMessage(msg("k$it", sender = "s$it"), true, it.toLong(), on) }
        assertEquals(listOf("k5", "k4", "k3"), box.inbox.map { it.key })
        box.onMessage(msg("k3", sender = "s3"), true, 10, on)
        assertEquals(listOf("k3", "k5", "k4"), box.inbox.map { it.key })
        assertTrue(box.inbox.first().autoReplied) // the first message from s3 was auto-replied
    }

    @Test fun failedReplyAllowsAnotherTry() {
        val box = DrivingInbox()
        box.onMessage(msg("1"), true, 0, on)
        box.replyFailed(msg("1"))
        assertFalse(box.inbox.single().autoReplied)
        assertEquals(DrivingInbox.DEFAULT_REPLY, box.onMessage(msg("2"), true, 1, on).autoReply)
    }

    @Test fun drivingWindowCoversShortStops() {
        assertTrue(DrivingWindow.isDriving(DriveState(moving = true), 0))
        assertTrue(DrivingWindow.isDriving(DriveState(moving = false, parkedSinceMs = 0), DrivingWindow.GRACE_MS - 1))
        assertFalse(DrivingWindow.isDriving(DriveState(moving = false, parkedSinceMs = 0), DrivingWindow.GRACE_MS))
        assertFalse(DrivingWindow.isDriving(DriveState(), 0))
    }
}
