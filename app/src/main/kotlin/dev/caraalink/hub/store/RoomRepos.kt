package dev.caraalink.hub.store

import dev.caraalink.hub.core.FuelFill
import dev.caraalink.hub.core.FuelRepo
import dev.caraalink.hub.core.MaintItem
import dev.caraalink.hub.core.MaintRepo
import dev.caraalink.hub.core.ParkingRepo
import dev.caraalink.hub.core.ParkingSpot
import dev.caraalink.hub.core.Trip
import dev.caraalink.hub.core.TripRepo
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map

// Room-backed implementations of the Hub repositories. A record with id 0 is new and gets the next id.

class RoomTripRepo(private val dao: TripDao) : TripRepo {
    override val trips: Flow<List<Trip>> = dao.all().map { list -> list.map { it.toTrip() } }
    override suspend fun save(t: Trip) {
        dao.upsert(TripEntity(t.id, t.startMs, t.endMs, t.km, t.maxKmh, t.avgKmh, t.costEgp, t.startLabel, t.endLabel, t.polyline))
    }

    private fun TripEntity.toTrip() = Trip(id, startMs, endMs, km, maxKmh, avgKmh, costEgp, startLabel, endLabel, polyline)
}

class RoomFuelRepo(private val dao: FuelDao) : FuelRepo {
    override val fills: Flow<List<FuelFill>> = dao.all().map { list ->
        list.map { FuelFill(it.id, it.atMs, it.liters, it.priceEgp, it.odometerKm, it.full) }
    }
    override suspend fun add(f: FuelFill) {
        dao.insert(FuelFillEntity(f.id, f.atMs, f.liters, f.priceEgp, f.odometerKm, f.full))
    }
    override val litersPer100: Flow<Float?> = fills.map { FuelMath.litersPer100(it) }.distinctUntilChanged()
}

class RoomMaintRepo(private val dao: MaintDao, private val nowMs: () -> Long = System::currentTimeMillis) : MaintRepo {
    override val items: Flow<List<MaintItem>> = dao.all().map { list ->
        list.map { MaintItem(it.id, it.name, it.everyKm, it.everyDays, it.lastKm, it.lastAtMs) }
    }
    override suspend fun upsert(i: MaintItem) {
        dao.upsert(MaintEntity(i.id, i.name, i.everyKm, i.everyDays, i.lastKm, i.lastAtMs))
    }
    override suspend fun markDone(id: Long, km: Float?) = dao.markDone(id, km, nowMs())
}

class RoomParkingRepo(private val dao: ParkingDao) : ParkingRepo {
    override val last: Flow<ParkingSpot?> = dao.last().map { e -> e?.let { ParkingSpot(it.lat, it.lon, it.atMs, it.label) } }
    override suspend fun save(p: ParkingSpot) {
        dao.insert(ParkingEntity(lat = p.lat, lon = p.lon, atMs = p.atMs, label = p.label))
        dao.trim()
    }
}
