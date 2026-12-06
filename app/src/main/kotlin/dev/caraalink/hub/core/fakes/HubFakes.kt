package dev.caraalink.hub.core.fakes

import java.time.Clock
import java.time.LocalDateTime
import java.time.ZoneId

/**
 * The prototype's sample data, one instance per source. Screens, previews and tests use it until the
 * live modules land. Build it with [fixed] for screenshots: the clock and every date stay put.
 */
class HubFakes(val clock: Clock = Clock.system(CAIRO)) {
    val drive = FakeDriveSource(clock)
    val media = FakeMediaSource()
    val nav = FakeNavSource()
    val prayer = FakePrayerSource(clock)
    val weather = FakeWeatherSource(clock)
    val trips = FakeTripRepo(clock)
    val fuel = FakeFuelRepo(clock)
    val maint = FakeMaintRepo(clock)
    val parking = FakeParkingRepo(clock)
    // FEATURES-v3 (WS0b)
    val road = FakeRoadSource()
    val motion = FakeMotionEvents()
    val hazards = FakeHazardRepo()
    val expenses = FakeExpenseRepo(clock)
    val documents = FakeDocumentRepo(clock)
    val driveEvents = FakeDriveEventRepo(clock)
    val perfRuns = FakePerfRepo(clock)
    val voice = FakeVoiceSource()
    val messages = FakeMessageSource()

    companion object {
        val CAIRO: ZoneId = ZoneId.of("Africa/Cairo")

        /** Saturday 5 December 2026, 16:34 in Cairo: 23 minutes before Maghrib, as in the prototype. */
        val SAMPLE_TIME: LocalDateTime = LocalDateTime.of(2026, 12, 5, 16, 34)

        fun fixed(at: LocalDateTime = SAMPLE_TIME): HubFakes = HubFakes(Clock.fixed(at.atZone(CAIRO).toInstant(), CAIRO))

        /** What the not-yet-live module factories hand out, so the whole app sees one set of fakes. */
        val shared: HubFakes by lazy { HubFakes() }
    }
}
