package dev.caraalink.hub.modules

import android.content.Context
import dev.caraalink.hub.core.WeatherSource
import dev.caraalink.hub.core.fakes.HubFakes

/** Live [WeatherSource] factory. Owned by WS2: replace the body with the real implementation. Until then: sample data. */
object WeatherModule {
    @Suppress("UNUSED_PARAMETER") // the live module will use it
    fun create(context: Context): WeatherSource = HubFakes.shared.weather
}
