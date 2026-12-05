package dev.caraalink.hub.modules

import android.content.Context
import dev.caraalink.hub.core.WeatherSource
import dev.caraalink.hub.core.fakes.HubFakes

/** Live [WeatherSource] factory. Owned by WS2: replace the body with the real implementation. Until then: sample data. */
object WeatherModule {
    fun create(context: Context): WeatherSource = HubFakes.shared.weather
}
