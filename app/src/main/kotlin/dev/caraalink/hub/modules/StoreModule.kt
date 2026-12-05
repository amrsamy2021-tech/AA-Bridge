package dev.caraalink.hub.modules

import android.content.Context
import dev.caraalink.hub.core.HubGraph
import dev.caraalink.hub.core.fakes.HubFakes

/** Live trip, fuel, maintenance and parking storage (Room). Owned by WS1: replace the body. Until then: sample data. */
object StoreModule {
    @Suppress("UNUSED_PARAMETER") // the live module will use it
    fun create(context: Context): HubGraph.Stores = HubFakes.shared.let {
        HubGraph.Stores(trips = it.trips, fuel = it.fuel, maint = it.maint, parking = it.parking)
    }
}
