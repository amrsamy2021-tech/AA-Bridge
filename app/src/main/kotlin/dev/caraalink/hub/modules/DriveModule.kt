package dev.caraalink.hub.modules

import android.content.Context
import dev.caraalink.hub.core.DriveSource
import dev.caraalink.hub.core.fakes.HubFakes

/** Live [DriveSource] factory. Owned by WS1: replace the body with the real implementation. Until then: sample data. */
object DriveModule {
    @Suppress("UNUSED_PARAMETER") // the live module will use it
    fun create(context: Context): DriveSource = HubFakes.shared.drive
}
