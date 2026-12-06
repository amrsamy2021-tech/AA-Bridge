package dev.caraalink.hub.store

import dev.caraalink.hub.core.CarDocument
import dev.caraalink.hub.core.DocumentKind
import dev.caraalink.hub.core.DocumentRepo
import dev.caraalink.hub.core.Expense
import dev.caraalink.hub.core.ExpenseCategory
import dev.caraalink.hub.core.ExpenseRepo
import dev.caraalink.hub.core.Hazard
import dev.caraalink.hub.core.HazardKind
import dev.caraalink.hub.core.HazardRepo
import dev.caraalink.hub.core.HazardSource
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

// Room-backed v3 repositories (WS0b). Enums are stored by name; an unknown name (a newer build's value) reads
// as the safest fallback instead of crashing. A record with id 0 is new; upsert returns its id either way.

private inline fun <reified E : Enum<E>> enumOr(name: String, fallback: E): E =
    enumValues<E>().firstOrNull { it.name == name } ?: fallback

private fun idOf(given: Long, returned: Long) = if (given != 0L) given else returned

class RoomExpenseRepo(private val dao: ExpenseDao) : ExpenseRepo {
    override val expenses: Flow<List<Expense>> = dao.all().map { list ->
        list.map { Expense(it.id, it.atMs, enumOr(it.category, ExpenseCategory.OTHER), it.amountEgp, it.note, it.odometerKm) }
    }
    override suspend fun upsert(e: Expense): Long =
        idOf(e.id, dao.upsert(ExpenseEntity(e.id, e.atMs, e.category.name, e.amountEgp, e.note, e.odometerKm)))
    override suspend fun delete(id: Long) = dao.delete(id)
}

class RoomDocumentRepo(private val dao: CarDocumentDao) : DocumentRepo {
    override val documents: Flow<List<CarDocument>> = dao.all().map { list ->
        list.map { CarDocument(it.id, enumOr(it.kind, DocumentKind.OTHER), it.title, it.expiresOnEpochDay, it.remindDaysBefore) }
    }
    override suspend fun upsert(d: CarDocument): Long =
        idOf(d.id, dao.upsert(CarDocumentEntity(d.id, d.kind.name, d.title, d.expiresOnEpochDay, d.remindDaysBefore)))
    override suspend fun delete(id: Long) = dao.delete(id)
}

class RoomHazardRepo(private val dao: HazardDao) : HazardRepo {
    override val all: Flow<List<Hazard>> = dao.all().map { list -> list.map { it.toHazard() } }
    override suspend fun upsert(h: Hazard): Long = idOf(h.id, dao.upsert(h.toEntity()))
    override suspend fun delete(id: Long) = dao.delete(id)
    override suspend fun replaceOsm(hazards: List<Hazard>) =
        dao.replaceOsm(hazards.map { it.copy(id = 0, source = HazardSource.OSM).toEntity() })

    private fun HazardEntity.toHazard() = Hazard(
        id, enumOr(kind, HazardKind.CAMERA), enumOr(source, HazardSource.USER), lat, lon, bearingDeg, limitKmh,
        confirmations, createdMs, note,
    )

    private fun Hazard.toEntity() = HazardEntity(
        id, kind.name, source.name, lat, lon, bearingDeg, limitKmh, confirmations, createdMs, note,
    )
}
