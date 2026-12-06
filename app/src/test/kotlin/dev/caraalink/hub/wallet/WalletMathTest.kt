package dev.caraalink.hub.wallet

import dev.caraalink.hub.core.CarDocument
import dev.caraalink.hub.core.DocumentKind
import dev.caraalink.hub.core.Expense
import dev.caraalink.hub.core.ExpenseCategory
import dev.caraalink.hub.core.FuelFill
import dev.caraalink.hub.core.Trip
import dev.caraalink.hub.wallet.DocReminder.Stage
import dev.caraalink.hub.wallet.WalletMath.Bucket
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.YearMonth
import java.time.ZoneId

class WalletMathTest {
    private val zone = ZoneId.of("Africa/Cairo")
    private fun at(d: Int, m: Int = 11, h: Int = 12) = LocalDateTime.of(2026, m, d, h, 0).atZone(zone).toInstant().toEpochMilli()
    private fun trip(d: Int, km: Float, m: Int = 11) = Trip(0, at(d, m), at(d, m) + 3_600_000, km, 90f, 50f, null, null, null, "")
    private fun fill(d: Int, egp: Float, m: Int = 11) = FuelFill(0, at(d, m), egp / 21f, egp, null, true)
    private fun spend(d: Int, c: ExpenseCategory, egp: Float, m: Int = 11) = Expense(0, at(d, m), c, egp, null, null)

    /** U-WL-1: cost per km = fuel (from the fill log) + expenses, over GPS km; nothing counted twice. */
    @Test fun costPerKm() {
        val month = WalletMath.month(
            YearMonth.of(2026, 11), zone,
            fills = listOf(fill(3, 1_560f), fill(18, 1_560f), fill(30, 500f, m = 10)),
            expenses = listOf(spend(5, ExpenseCategory.MAINTENANCE, 950f), spend(9, ExpenseCategory.WASH, 300f),
                spend(1, ExpenseCategory.PARKING, 280f), spend(2, ExpenseCategory.FINES, 200f), spend(1, ExpenseCategory.TOLLS, 50f, m = 12)),
            trips = listOf(trip(2, 1_200f), trip(20, 1_330f), trip(28, 99f, m = 10)),
        )
        assertEquals(2_530f, month.km, 0.01f)
        assertEquals(4_850f, month.total, 0.01f)
        assertEquals(4_850f / 2_530f, month.costPerKm!!, 0.0001f)
        assertEquals(listOf(Bucket.FUEL, Bucket.MAINTENANCE, Bucket.WASH, Bucket.PARKING, Bucket.FINES), month.byBucket.map { it.first })
        assertEquals(3_120f, month.byBucket.first().second, 0.01f)
    }

    @Test fun noCostPerKmForAFewKilometres() {
        val month = WalletMath.month(YearMonth.of(2026, 11), zone, listOf(fill(3, 300f)), emptyList(), listOf(trip(3, 12f)))
        assertNull(month.costPerKm)
    }

    @Test fun recentMixesFillsAndExpensesNewestFirst() {
        val r = WalletMath.recent(listOf(fill(3, 798f), fill(1, 100f)), listOf(spend(2, ExpenseCategory.WASH, 150f), spend(4, ExpenseCategory.FINES, 200f)))
        assertEquals(listOf(Bucket.FINES, Bucket.FUEL, Bucket.WASH), r.map { it.bucket })
    }

    private fun doc(expires: LocalDate, remind: Int = 14) = CarDocument(7, DocumentKind.INSURANCE, null, expires.toEpochDay(), remind)

    /** U-WL-2: fires once at remind-days, again on the expiry day, never twice for one stage. */
    @Test fun documentReminder() {
        val expiry = LocalDate.of(2026, 12, 15)
        val d = doc(expiry)
        assertNull(DocReminder.toAnnounce(d, expiry.minusDays(15), null))
        assertEquals(Stage.SOON, DocReminder.toAnnounce(d, expiry.minusDays(14), null))
        assertNull(DocReminder.toAnnounce(d, expiry.minusDays(13), Stage.SOON))
        assertNull(DocReminder.toAnnounce(d, expiry.minusDays(1), Stage.SOON))
        assertEquals(Stage.EXPIRED, DocReminder.toAnnounce(d, expiry, Stage.SOON))
        assertNull(DocReminder.toAnnounce(d, expiry.plusDays(3), Stage.EXPIRED))
        // Installed late: straight to the expiry reminder.
        assertEquals(Stage.EXPIRED, DocReminder.toAnnounce(d, expiry.plusDays(2), null))
    }

    @Test fun renewalStartsOver() {
        val old = doc(LocalDate.of(2026, 12, 15))
        val renewed = old.copy(expiresOnEpochDay = LocalDate.of(2027, 12, 15).toEpochDay())
        assert(DocReminder.memoKey(old) != DocReminder.memoKey(renewed))
        assertEquals(Stage.OK, DocReminder.stage(renewed, LocalDate.of(2026, 12, 16)))
    }
}
