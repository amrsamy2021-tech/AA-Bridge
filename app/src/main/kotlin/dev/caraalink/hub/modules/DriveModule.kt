package dev.caraalink.hub.modules

import android.content.Context
import dev.caraalink.hub.core.DriveSource
import dev.caraalink.hub.drive.LiveDriveSource

/** Live [DriveSource]: the phone's GPS through the drive engine, saving trips and parking to the Hub database. */
object DriveModule {
    @Volatile private var instance: LiveDriveSource? = null

    fun create(context: Context): DriveSource = instance ?: synchronized(this) {
        instance ?: StoreModule.create(context).let { stores ->
            LiveDriveSource(context.applicationContext, stores.trips, stores.parking, stores.fuel)
        }.also { instance = it }
    }
}
