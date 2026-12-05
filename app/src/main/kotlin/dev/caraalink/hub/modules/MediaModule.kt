package dev.caraalink.hub.modules

import android.content.Context
import dev.caraalink.hub.core.MediaSource
import dev.caraalink.hub.core.fakes.HubFakes

/** Live [MediaSource] factory. Owned by WS3: replace the body with the real implementation. Until then: sample data. */
object MediaModule {
    @Suppress("UNUSED_PARAMETER") // the live module will use it
    fun create(context: Context): MediaSource = HubFakes.shared.media
}
