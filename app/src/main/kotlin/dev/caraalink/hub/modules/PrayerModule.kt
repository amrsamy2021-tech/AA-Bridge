package dev.caraalink.hub.modules

import android.content.Context
import dev.caraalink.hub.core.PrayerSource
import dev.caraalink.hub.core.fakes.HubFakes

/** Live [PrayerSource] factory. Owned by WS2: replace the body with the real implementation. Until then: sample data. */
object PrayerModule {
    fun create(context: Context): PrayerSource = HubFakes.shared.prayer
}
