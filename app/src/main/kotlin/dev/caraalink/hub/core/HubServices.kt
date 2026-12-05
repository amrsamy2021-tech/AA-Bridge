package dev.caraalink.hub.core

import dev.caraalink.hub.core.fakes.HubFakes

/**
 * Where every car screen gets its data. Filled by [HubGraph.install] in the app,
 * or by [installFakes] in tests and in the Hub preview's fake mode.
 */
object HubServices {  // filled by HubGraph.install(context); tests call installFakes()
    lateinit var drive: DriveSource; lateinit var media: MediaSource; lateinit var nav: NavSource
    lateinit var prayer: PrayerSource; lateinit var weather: WeatherSource
    lateinit var trips: TripRepo; lateinit var fuel: FuelRepo; lateinit var maint: MaintRepo; lateinit var parking: ParkingRepo

    /** True once something (real modules or fakes) has filled every slot. */
    val installed: Boolean get() = ::drive.isInitialized && ::parking.isInitialized

    /** The prototype's sample data, fixed in time when [fakes] is built with a fixed clock. */
    fun installFakes(fakes: HubFakes = HubFakes()) {
        drive = fakes.drive; media = fakes.media; nav = fakes.nav
        prayer = fakes.prayer; weather = fakes.weather
        trips = fakes.trips; fuel = fakes.fuel; maint = fakes.maint; parking = fakes.parking
    }
}
