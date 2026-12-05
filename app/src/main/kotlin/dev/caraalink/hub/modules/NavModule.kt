package dev.caraalink.hub.modules

import android.content.Context
import dev.caraalink.hub.core.NavSource
import dev.caraalink.hub.core.fakes.HubFakes

/** Live [NavSource] factory. Owned by WS3: replace the body with the real implementation. Until then: sample data. */
object NavModule {
    @Suppress("UNUSED_PARAMETER") // the live module will use it
    fun create(context: Context): NavSource = HubFakes.shared.nav
}
