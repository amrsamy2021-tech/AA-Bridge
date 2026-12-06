package dev.caraalink.hub.modules

import android.content.Context
import dev.caraalink.hub.core.HubGraph
import dev.caraalink.hub.store.HubDatabase
import dev.caraalink.hub.store.RoomDocumentRepo
import dev.caraalink.hub.store.RoomDriveEventRepo
import dev.caraalink.hub.store.RoomExpenseRepo
import dev.caraalink.hub.store.RoomFuelRepo
import dev.caraalink.hub.store.RoomHazardRepo
import dev.caraalink.hub.store.RoomMaintRepo
import dev.caraalink.hub.store.RoomParkingRepo
import dev.caraalink.hub.store.RoomPerfRepo
import dev.caraalink.hub.store.RoomTripRepo

/** Live trip, fuel, maintenance and parking storage: the Hub's Room database. One set per process. */
object StoreModule {
    @Volatile private var instance: HubGraph.Stores? = null

    fun create(context: Context): HubGraph.Stores = instance ?: synchronized(this) {
        instance ?: HubDatabase.get(context).let { db ->
            HubGraph.Stores(
                trips = RoomTripRepo(db.trips()),
                fuel = RoomFuelRepo(db.fuel()),
                maint = RoomMaintRepo(db.maint()),
                parking = RoomParkingRepo(db.parking()),
                expenses = RoomExpenseRepo(db.expenses()),
                documents = RoomDocumentRepo(db.documents()),
                hazards = RoomHazardRepo(db.hazards()),
                driveEvents = RoomDriveEventRepo(db.driveEvents()),
                perfRuns = RoomPerfRepo(db.perfRuns()),
            )
        }.also { instance = it }
    }
}
