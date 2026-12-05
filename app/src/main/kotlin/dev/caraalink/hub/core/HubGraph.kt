package dev.caraalink.hub.core

import android.content.Context
import dev.caraalink.hub.modules.DriveModule
import dev.caraalink.hub.modules.MediaModule
import dev.caraalink.hub.modules.NavModule
import dev.caraalink.hub.modules.PrayerModule
import dev.caraalink.hub.modules.StoreModule
import dev.caraalink.hub.modules.WeatherModule

/**
 * Wires the live modules into [HubServices]. Each workstream replaces only the body
 * of its own factory in `hub/modules/`, so this file does not change again.
 */
object HubGraph {

    /** Bundles the four repositories one storage module provides. */
    data class Stores(val trips: TripRepo, val fuel: FuelRepo, val maint: MaintRepo, val parking: ParkingRepo)

    @Volatile private var liveInstalled = false

    /** Live data. Safe to call more than once; only the first call builds the modules. */
    @Synchronized
    fun install(context: Context) {
        if (liveInstalled) return
        val ctx = context.applicationContext
        val stores = StoreModule.create(ctx)
        HubServices.drive = DriveModule.create(ctx)
        HubServices.media = MediaModule.create(ctx)
        HubServices.nav = NavModule.create(ctx)
        HubServices.prayer = PrayerModule.create(ctx)
        HubServices.weather = WeatherModule.create(ctx)
        HubServices.trips = stores.trips
        HubServices.fuel = stores.fuel
        HubServices.maint = stores.maint
        HubServices.parking = stores.parking
        liveInstalled = true
    }

    /** Switches to the prototype's sample data (Hub preview "fake" mode); [install] rebuilds live afterwards. */
    @Synchronized
    fun installFakes() {
        HubServices.installFakes()
        liveInstalled = false
    }
}
