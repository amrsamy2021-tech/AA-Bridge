package dev.caraalink.hub.core.fakes

import dev.caraalink.hub.core.FuelFill
import dev.caraalink.hub.core.FuelRepo
import dev.caraalink.hub.core.MaintItem
import dev.caraalink.hub.core.MaintRepo
import dev.caraalink.hub.core.ParkingRepo
import dev.caraalink.hub.core.ParkingSpot
import dev.caraalink.hub.core.Trip
import dev.caraalink.hub.core.TripRepo
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import java.time.Clock
import java.time.Duration

private const val HOUR = 3_600_000L
private const val DAY = 24 * HOUR

/** The prototype's "رحلاتي" list: today's commute, yesterday, last Friday's trip to the coast. */
class FakeTripRepo(clock: Clock) : TripRepo {
    private val now = clock.millis()
    private val list = MutableStateFlow(
        listOf(
            Trip(3, now - 8 * HOUR, now - 8 * HOUR + 58 * 60_000, 47.3f, 82f, 49f, 82f, "البيت", "الشغل", SAMPLE_POLYLINE),
            Trip(2, now - DAY - 3 * HOUR, now - DAY - 3 * HOUR + 24 * 60_000, 12.8f, 61f, 32f, 22f, "الشغل", "النادي", SAMPLE_POLYLINE),
            Trip(1, now - 8 * DAY, now - 8 * DAY + Duration.ofMinutes(175).toMillis(), 240f, 121f, 82f, 410f, "القاهرة", "الساحل", SAMPLE_POLYLINE),
        ),
    )
    override val trips: Flow<List<Trip>> = list
    override suspend fun save(t: Trip) = list.update { listOf(t) + it.filter { old -> old.id != t.id } }

    companion object {
        /** Google encoded polyline of a short Cairo route, so route drawing has something real to parse. */
        const val SAMPLE_POLYLINE = "a~l~Fjk~uOwHJy@P"
    }
}

/** Six months of spend in the prototype's fuel chart, 7.9 L/100 km, last fill 20 L for 280 EGP. */
class FakeFuelRepo(clock: Clock) : FuelRepo {
    private val now = clock.millis()
    private val list = MutableStateFlow(
        listOf(
            FuelFill(6, now - 2 * DAY, 20f, 280f, 16_200f, full = true),
            FuelFill(5, now - 9 * DAY, 36f, 504f, 15_750f, full = true),
            FuelFill(4, now - 23 * DAY, 30f, 420f, 15_300f, full = false),
        ),
    )
    override val fills: Flow<List<FuelFill>> = list
    override suspend fun add(f: FuelFill) = list.update { listOf(f) + it }
    override val litersPer100: Flow<Float?> = list.map { 7.9f }
}

/** Oil change soon, air filter fine, licence in 43 days, insurance in 5 (prototype's maintenance screen). */
class FakeMaintRepo(clock: Clock) : MaintRepo {
    private val now = clock.millis()
    private val list = MutableStateFlow(
        listOf(
            MaintItem(1, "تغيير الزيت", everyKm = 5_000, everyDays = null, lastKm = 12_000f, lastAtMs = now - 120 * DAY),
            MaintItem(2, "فلتر الهوا", everyKm = 10_000, everyDays = null, lastKm = 12_400f, lastAtMs = now - 100 * DAY),
            MaintItem(3, "تجديد الرخصة", everyKm = null, everyDays = 365, lastKm = null, lastAtMs = now - 322 * DAY),
            MaintItem(4, "التأمين", everyKm = null, everyDays = 365, lastKm = null, lastAtMs = now - 360 * DAY),
        ),
    )
    override val items: Flow<List<MaintItem>> = list
    override suspend fun upsert(i: MaintItem) = list.update { old -> old.filter { it.id != i.id } + i }
    override suspend fun markDone(id: Long, km: Float?) =
        list.update { old -> old.map { if (it.id == id) it.copy(lastKm = km ?: it.lastKm, lastAtMs = now) else it } }
}

class FakeParkingRepo(clock: Clock) : ParkingRepo {
    private val spot = MutableStateFlow<ParkingSpot?>(ParkingSpot(30.0444, 31.2357, clock.millis() - HOUR, "شارع التسعين"))
    override val last: Flow<ParkingSpot?> = spot
    override suspend fun save(p: ParkingSpot) { spot.value = p }
}
