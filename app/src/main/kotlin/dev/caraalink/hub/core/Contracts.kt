package dev.caraalink.hub.core

import android.graphics.Bitmap
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.StateFlow
import java.time.LocalDate
import java.time.ZonedDateTime

// The Hub's contracts (PLAN.md section 2). Car screens read only these, never Android APIs.
// Owned by WS0: a change here goes through one small PR that every workstream rebases on.

data class DriveState(
    val hasFix: Boolean = false, val speedKmh: Float = 0f, val lat: Double? = null, val lon: Double? = null,
    val bearing: Float? = null, val moving: Boolean = false, val parkedSinceMs: Long? = null,
    val tripKm: Float = 0f, val tripMinutes: Float = 0f, val tripMaxKmh: Float = 0f, val overLimit: Boolean = false,
)
interface DriveSource { val state: StateFlow<DriveState>; fun start(); fun stop() }

data class NowPlaying(val title: String, val artist: String?, val art: Bitmap?, val playing: Boolean,
                      val positionMs: Long?, val durationMs: Long?, val sourcePackage: String)
enum class MediaCmd { PLAY_PAUSE, NEXT, PREVIOUS }
interface MediaSource { val nowPlaying: StateFlow<NowPlaying?>; fun send(cmd: MediaCmd) }

/** [remainingKm] = distance left to the destination when Maps shows it (travel auto-start), else null. */
data class NavStep(
    val instruction: String, val distance: String?, val street: String?, val eta: String?, val icon: Bitmap?,
    val remainingKm: Float? = null,
)
interface NavSource { val step: StateFlow<NavStep?> }

data class PrayerTime(val name: PrayerName, val at: ZonedDateTime)
enum class PrayerName { FAJR, SUNRISE, DHUHR, ASR, MAGHRIB, ISHA }
data class PrayerDay(val date: LocalDate, val times: List<PrayerTime>, val qiblaDeg: Double, val hijri: String)
interface PrayerSource { val today: StateFlow<PrayerDay?>; val next: StateFlow<PrayerTime?> }

data class Weather(val tempC: Int, val code: Int, val maxC: Int, val minC: Int, val city: String?, val fetchedAtMs: Long)
interface WeatherSource { val weather: StateFlow<Weather?>; fun refresh() }

data class Trip(val id: Long, val startMs: Long, val endMs: Long, val km: Float, val maxKmh: Float, val avgKmh: Float,
                val costEgp: Float?, val startLabel: String?, val endLabel: String?, val polyline: String)
data class FuelFill(val id: Long, val atMs: Long, val liters: Float, val priceEgp: Float, val odometerKm: Float?, val full: Boolean)
data class MaintItem(val id: Long, val name: String, val everyKm: Int?, val everyDays: Int?, val lastKm: Float?, val lastAtMs: Long?)
data class ParkingSpot(val lat: Double, val lon: Double, val atMs: Long, val label: String?)
interface TripRepo { val trips: Flow<List<Trip>>; suspend fun save(t: Trip) }
interface FuelRepo { val fills: Flow<List<FuelFill>>; suspend fun add(f: FuelFill); val litersPer100: Flow<Float?> }
interface MaintRepo { val items: Flow<List<MaintItem>>; suspend fun upsert(i: MaintItem); suspend fun markDone(id: Long, km: Float?) }
interface ParkingRepo { val last: Flow<ParkingSpot?>; suspend fun save(p: ParkingSpot) }

enum class HubScreen {
    WELCOME, HOME, SPEEDO, PRAYER, TRIPS, FUEL, MAINT, VIDEO, PARKED, WAITING,
    // FEATURES-v3 (WS0b): WS5 adhkar, WS6 wallet/report/perf, WS7 road, WS8 voice/messages, WS9 travel, WS10 dashcam.
    ADHKAR, WALLET, REPORT, PERF, ROAD, VOICE, MESSAGES, TRAVEL, DASHCAM,
}
interface HubNavigator { fun go(s: HubScreen); fun back(): Boolean; fun openAndroidAuto() }
