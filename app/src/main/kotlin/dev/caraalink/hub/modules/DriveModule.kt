package dev.caraalink.hub.modules

import android.content.Context
import dev.caraalink.hub.core.DriveSource
import dev.caraalink.hub.drive.LiveDriveSource
import dev.caraalink.hub.insights.LiveDriveInsights

/** Live [DriveSource]: the phone's GPS through the drive engine, saving trips and parking to the Hub database. */
object DriveModule {
    @Volatile private var instance: LiveDriveSource? = null

    fun create(context: Context): DriveSource = instance ?: synchronized(this) {
        instance ?: StoreModule.create(context).let { stores ->
            val app = context.applicationContext
            LiveDriveSource(app, stores.trips, stores.parking, stores.fuel, LiveDriveInsights(app, stores.driveEvents, stores.perfRuns))
        }.also { instance = it }
    }
}
