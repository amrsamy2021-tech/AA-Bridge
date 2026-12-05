package dev.caraalink.hub.core.fakes

import dev.caraalink.hub.core.DriveSource
import dev.caraalink.hub.core.DriveState
import dev.caraalink.hub.core.MediaCmd
import dev.caraalink.hub.core.MediaSource
import dev.caraalink.hub.core.NavSource
import dev.caraalink.hub.core.NavStep
import dev.caraalink.hub.core.NowPlaying
import dev.caraalink.hub.core.PrayerDay
import dev.caraalink.hub.core.PrayerName
import dev.caraalink.hub.core.PrayerSource
import dev.caraalink.hub.core.PrayerTime
import dev.caraalink.hub.core.Weather
import dev.caraalink.hub.core.WeatherSource
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import java.time.Clock
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZonedDateTime
import java.time.chrono.HijrahDate
import java.time.temporal.ChronoField

/** Parked in Cairo after the prototype's sample trip. [setSpeed] drives it from tests and the preview. */
class FakeDriveSource(private val clock: Clock, var limitKmh: Int = 90) : DriveSource {
    private val _state = MutableStateFlow(
        DriveState(
            hasFix = true, speedKmh = 0f, lat = 30.0444, lon = 31.2357, bearing = 0f, moving = false,
            parkedSinceMs = clock.millis(), tripKm = 47.3f, tripMinutes = 58f, tripMaxKmh = 49f, overLimit = false,
        ),
    )
    override val state: StateFlow<DriveState> = _state.asStateFlow()
    var started = false
        private set

    override fun start() { started = true }
    override fun stop() { started = false }

    fun setSpeed(kmh: Float) = _state.update {
        val moving = kmh > 8f
        it.copy(
            speedKmh = kmh, moving = moving, parkedSinceMs = if (moving) null else it.parkedSinceMs ?: clock.millis(),
            tripMaxKmh = maxOf(it.tripMaxKmh, kmh), overLimit = kmh > limitKmh,
        )
    }

    fun set(state: DriveState) { _state.value = state }
}

class FakeMediaSource : MediaSource {
    private val _now = MutableStateFlow<NowPlaying?>(
        NowPlaying("اسم الأغنية", "اسم الفنان", null, playing = true, positionMs = 63_000, durationMs = 215_000,
            sourcePackage = "com.spotify.music"),
    )
    override val nowPlaying: StateFlow<NowPlaying?> = _now.asStateFlow()
    val sent = mutableListOf<MediaCmd>()

    override fun send(cmd: MediaCmd) {
        sent += cmd
        if (cmd == MediaCmd.PLAY_PAUSE) _now.update { it?.copy(playing = !it.playing) }
    }

    fun set(value: NowPlaying?) { _now.value = value }
}

class FakeNavSource : NavSource {
    private val _step = MutableStateFlow<NavStep?>(NavStep("انعطف يمين", "300 م", "شارع التسعين", "4:42 م", null))
    override val step: StateFlow<NavStep?> = _step.asStateFlow()
    fun set(value: NavStep?) { _step.value = value }
}

/** Cairo's times for 5 December 2026 (prototype), laid on whatever day the clock says. */
class FakePrayerSource(private val clock: Clock) : PrayerSource {
    private val _today = MutableStateFlow<PrayerDay?>(dayOf(LocalDate.now(clock)))
    private val _next = MutableStateFlow(nextAfter(ZonedDateTime.now(clock)))
    override val today: StateFlow<PrayerDay?> = _today.asStateFlow()
    override val next: StateFlow<PrayerTime?> = _next.asStateFlow()

    private fun dayOf(date: LocalDate): PrayerDay {
        val zone = clock.zone
        val times = SAMPLE.map { (name, t) -> PrayerTime(name, ZonedDateTime.of(date, t, zone)) }
        return PrayerDay(date, times, qiblaDeg = 136.1, hijri = hijriArabic(date))
    }

    private fun nextAfter(now: ZonedDateTime): PrayerTime {
        val today = dayOf(now.toLocalDate()).times.filter { it.name != PrayerName.SUNRISE }
        return today.firstOrNull { it.at.isAfter(now) } ?: dayOf(now.toLocalDate().plusDays(1)).times.first()
    }

    companion object {
        val SAMPLE = listOf(
            PrayerName.FAJR to LocalTime.of(5, 8), PrayerName.SUNRISE to LocalTime.of(6, 38),
            PrayerName.DHUHR to LocalTime.of(11, 49), PrayerName.ASR to LocalTime.of(14, 36),
            PrayerName.MAGHRIB to LocalTime.of(16, 57), PrayerName.ISHA to LocalTime.of(18, 21),
        )
        private val MONTHS = listOf(
            "محرم", "صفر", "ربيع الأول", "ربيع الآخر", "جمادى الأولى", "جمادى الآخرة",
            "رجب", "شعبان", "رمضان", "شوال", "ذو القعدة", "ذو الحجة",
        )

        /** "25 جمادى الآخرة 1448" (Umm al-Qura, no offset). WS2 owns the real one with the user's offset. */
        fun hijriArabic(date: LocalDate): String {
            val h = HijrahDate.from(date)
            return "${h.get(ChronoField.DAY_OF_MONTH)} ${MONTHS[h.get(ChronoField.MONTH_OF_YEAR) - 1]} ${h.get(ChronoField.YEAR)}"
        }
    }
}

class FakeWeatherSource(private val clock: Clock) : WeatherSource {
    private val _weather = MutableStateFlow<Weather?>(Weather(21, 2, 23, 14, "القاهرة", clock.millis()))
    override val weather: StateFlow<Weather?> = _weather.asStateFlow()
    var refreshes = 0
        private set
    override fun refresh() { refreshes++ }
    fun set(value: Weather?) { _weather.value = value }
}
