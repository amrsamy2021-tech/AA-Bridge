package dev.caraalink.hub.ui.ws6

import dev.caraalink.hub.core.DriveEvent
import dev.caraalink.hub.core.DriveEventKind
import dev.caraalink.hub.core.DriveEventRepo
import dev.caraalink.hub.core.Trip
import dev.caraalink.hub.core.TripRepo
import dev.caraalink.hub.core.fakes.FakeTripRepo
import dev.caraalink.hub.core.fakes.HubFakes
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import java.time.LocalDateTime
import java.time.YearMonth

/** A busy month for the report goldens: about 2,500 km in November, a quieter October before it. */
object Ws6Fixtures {
    /** Friday 28 November 2026, 18:00 in Cairo. */
    val REPORT_TIME: LocalDateTime = LocalDateTime.of(2026, 11, 28, 18, 0)

    private fun ms(t: LocalDateTime) = t.atZone(HubFakes.CAIRO).toInstant().toEpochMilli()

    fun trip(id: Long, start: LocalDateTime, minutes: Int, km: Float) =
        Trip(id, ms(start), ms(start) + minutes * 60_000L, km, 110f, km / (minutes / 60f), null, "البيت", "الشغل", FakeTripRepo.SAMPLE_POLYLINE)

    fun monthTrips(): List<Trip> {
        val nov = YearMonth.of(2026, 11)
        val list = ArrayList<Trip>()
        var id = 1L
        for (d in 1..27) {
            list += trip(id++, nov.atDay(d).atTime(8, 10), 55, 47f)
            list += trip(id++, nov.atDay(d).atTime(17, 30), 70, 46f)
        }
        list += trip(id++, nov.atDay(14).atTime(21, 0), 170, 210f)
        list += trip(id++, nov.atDay(20).atTime(0, 30), 60, 40f)
        for (d in 3..28 step 2) list += trip(id++, YearMonth.of(2026, 10).atDay(d).atTime(9, 0), 60, 60f)
        return list
    }

    fun events(): List<DriveEvent> {
        val nov = YearMonth.of(2026, 11)
        var id = 1L
        return (1..6).map { DriveEvent(id++, ms(nov.atDay(it * 4).atTime(8, 30)), DriveEventKind.HARD_BRAKE, 12f, null, null) } +
            (1..9).map { DriveEvent(id++, ms(nov.atDay(it * 3).atTime(17, 40)), DriveEventKind.HARD_ACCEL, 10f, null, null) } +
            listOf(DriveEvent(id++, ms(nov.atDay(14).atTime(22, 0)), DriveEventKind.OVER_LIMIT, 3_400f, null, null)) +
            (1..5).map { DriveEvent(id++, ms(YearMonth.of(2026, 10).atDay(it * 5).atTime(9, 20)), DriveEventKind.HARD_BRAKE, 12f, null, null) }
    }

    class Trips(list: List<Trip>) : TripRepo {
        private val flow = MutableStateFlow(list)
        override val trips: Flow<List<Trip>> = flow
        override suspend fun save(t: Trip) = flow.update { it + t }
    }

    class Events(list: List<DriveEvent>) : DriveEventRepo {
        private val flow = MutableStateFlow(list)
        override fun since(fromMs: Long): Flow<List<DriveEvent>> = flow.map { all -> all.filter { it.atMs >= fromMs } }
        override suspend fun add(e: DriveEvent): Long { flow.update { it + e }; return e.id }
    }
}
