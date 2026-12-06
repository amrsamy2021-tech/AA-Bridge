package dev.caraalink.hub.wallet

import dev.caraalink.hub.core.CarDocument
import java.time.LocalDate
import java.time.temporal.ChronoUnit

/**
 * When a car paper needs a reminder (FEATURES-v3 F5, U-WL-2): once when [CarDocument.remindDaysBefore] are left, and
 * once more on the expiry day. Renewing (a new expiry date) starts over.
 */
object DocReminder {
    /** How urgent a paper is; ordered, so a later stage outranks an earlier one. */
    enum class Stage { OK, SOON, EXPIRED }

    fun expiresOn(doc: CarDocument): LocalDate = LocalDate.ofEpochDay(doc.expiresOnEpochDay)

    fun daysLeft(doc: CarDocument, today: LocalDate): Long = ChronoUnit.DAYS.between(today, expiresOn(doc))

    fun stage(doc: CarDocument, today: LocalDate): Stage {
        val left = daysLeft(doc, today)
        return when {
            left <= 0 -> Stage.EXPIRED
            left <= doc.remindDaysBefore -> Stage.SOON
            else -> Stage.OK
        }
    }

    /**
     * The stage to announce now, or null. [notified] is what was last announced for this paper and expiry date
     * (see [memoKey]); a stage is announced only once.
     */
    fun toAnnounce(doc: CarDocument, today: LocalDate, notified: Stage?): Stage? {
        val now = stage(doc, today)
        if (now == Stage.OK) return null
        return now.takeIf { notified == null || it > notified }
    }

    /** Where the last announced stage is remembered: tied to the expiry date, so a renewal resets it. */
    fun memoKey(doc: CarDocument): String = "hub_doc_notified_${doc.id}_${doc.expiresOnEpochDay}"
}
