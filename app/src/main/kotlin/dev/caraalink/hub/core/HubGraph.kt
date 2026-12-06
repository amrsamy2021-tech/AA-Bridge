package dev.caraalink.hub.core

import android.content.Context
import dev.caraalink.hub.modules.DriveModule
import dev.caraalink.hub.modules.MediaModule
import dev.caraalink.hub.modules.MessageModule
import dev.caraalink.hub.modules.MotionModule
import dev.caraalink.hub.modules.RoadModule
import dev.caraalink.hub.modules.VoiceModule
import dev.caraalink.hub.modules.NavModule
import dev.caraalink.hub.modules.PrayerModule
import dev.caraalink.hub.modules.StoreModule
import dev.caraalink.hub.modules.WeatherModule

/**
 * Wires the live modules into [HubServices]. Each workstream replaces only the body
 * of its own factory in `hub/modules/`, so this file does not change again.
 */
object HubGraph {

    /** Bundles the repositories one storage module provides. */
    data class Stores(
        val trips: TripRepo, val fuel: FuelRepo, val maint: MaintRepo, val parking: ParkingRepo,
        // FEATURES-v3 (WS0b)
        val expenses: ExpenseRepo, val documents: DocumentRepo, val hazards: HazardRepo,
        val driveEvents: DriveEventRepo, val perfRuns: PerfRepo,
    )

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
        // FEATURES-v3 (WS0b): one factory per module, owners replace only their factory body.
        HubServices.expenses = stores.expenses
        HubServices.documents = stores.documents
        HubServices.hazards = stores.hazards
        HubServices.driveEvents = stores.driveEvents
        HubServices.perfRuns = stores.perfRuns
        HubServices.road = RoadModule.create(ctx)
        HubServices.motion = MotionModule.create(ctx)
        HubServices.voice = VoiceModule.create(ctx)
        HubServices.messages = MessageModule.create(ctx)
        liveInstalled = true
    }

    /** Switches to the prototype's sample data (Hub preview "fake" mode); [install] rebuilds live afterwards. */
    @Synchronized
    fun installFakes() {
        HubServices.installFakes()
        liveInstalled = false
    }
}
