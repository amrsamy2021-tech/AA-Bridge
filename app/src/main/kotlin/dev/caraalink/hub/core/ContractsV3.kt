package dev.caraalink.hub.core

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow

// v3 contracts (FEATURES-v3 §4, WS0b). Same rule as Contracts.kt: screens read only these; a change goes
// through one small WS0b PR. Owners: road/motion/fatigue = WS7, wallet/report/perf = WS6,
// voice/messages/guest = WS8, travel = WS9.

// ── Road: speed limits, cameras, bumps (WS7) ─────────────────────────────────────────────────────────

enum class HazardKind { CAMERA, BUMP }

/** Where a hazard came from. User-added ones are never touched by an OSM refresh. */
enum class HazardSource { OSM, USER, LEARNED }

/**
 * A fixed point on the road. [bearingDeg] is the travel direction it applies to (null = both ways);
 * [limitKmh] is the camera's limit when known. [confirmations] counts hits for learned bumps.
 */
data class Hazard(
    val id: Long, val kind: HazardKind, val source: HazardSource, val lat: Double, val lon: Double,
    val bearingDeg: Float?, val limitKmh: Int?, val confirmations: Int, val createdMs: Long, val note: String?,
)

/** A hazard ahead of the car, with the distance along the current heading. */
data class HazardAhead(val hazard: Hazard, val distanceM: Int)

enum class LimitSource { OSM, DEFAULT, USER }

enum class FatigueReason { LONG_DRIVE, NIGHT_DRIVE }

enum class RestStopKind { REST_AREA, CAFE, FUEL }

data class RestStop(val name: String?, val kind: RestStopKind, val lat: Double, val lon: Double, val distanceM: Int)

/** Rule-based (time and hour), not detection. [restStop] is the nearest one ahead when known. */
data class FatigueAlert(val reason: FatigueReason, val drivingMinutes: Int, val restStop: RestStop?)

/** [justAddedCameraId] is set for a few seconds after a camera is added, for the undo toast. */
data class RoadState(
    val limitKmh: Int? = null, val limitSource: LimitSource = LimitSource.DEFAULT,
    val nextCamera: HazardAhead? = null, val nextBump: HazardAhead? = null,
    val fatigue: FatigueAlert? = null, val justAddedCameraId: Long? = null,
)

interface RoadSource {
    val road: StateFlow<RoadState>
    /** Adds a USER camera at the current fix and heading (bar pin, voice). Null when there is no fix. */
    suspend fun addCameraHere(): Long?
    suspend fun undoAddCamera(id: Long)
    /** The driver says a learned bump is not real. */
    suspend fun notABump(id: Long)
    fun snoozeFatigue()
    fun dismissFatigue()
}

interface HazardRepo {
    val all: Flow<List<Hazard>>
    /** Returns the new or updated id. */
    suspend fun upsert(h: Hazard): Long
    suspend fun delete(id: Long)
    /** Replaces every OSM hazard (refresh); USER and LEARNED rows stay as they are. */
    suspend fun replaceOsm(hazards: List<Hazard>)
}

// ── Motion: one sensor engine, many consumers (WS7 writes it; WS6 report/perf and dashcam read it) ──

sealed interface MotionEvent {
    val atMs: Long
    /** Deceleration in g (positive). */
    data class HardBrake(override val atMs: Long, val g: Float, val lat: Double?, val lon: Double?) : MotionEvent
    data class HardAccel(override val atMs: Long, val g: Float, val lat: Double?, val lon: Double?) : MotionEvent
    /** Vertical jolt in g along gravity. */
    data class Bump(override val atMs: Long, val g: Float, val lat: Double?, val lon: Double?, val bearingDeg: Float?) : MotionEvent
    /** The phone is (or stopped being) firmly mounted; sensor features pause while it is handheld. */
    data class Mounted(override val atMs: Long, val mounted: Boolean) : MotionEvent
}

interface MotionEvents {
    val events: SharedFlow<MotionEvent>
    val mounted: StateFlow<Boolean>
}

// ── Driving report and performance (WS6) ─────────────────────────────────────────────────────────────

enum class DriveEventKind { HARD_BRAKE, HARD_ACCEL, OVER_LIMIT }

/** [value] = km/h per s for brake/accel, seconds over the limit for OVER_LIMIT. */
data class DriveEvent(val id: Long, val atMs: Long, val kind: DriveEventKind, val value: Float, val lat: Double?, val lon: Double?)

interface DriveEventRepo {
    fun since(fromMs: Long): Flow<List<DriveEvent>>
    suspend fun add(e: DriveEvent): Long
}

enum class PerfKind { ZERO_100, MID_80_120, QUARTER_MILE_400M, BRAKE_100_0 }

data class SpeedSample(val tMs: Long, val kmh: Float)

/** [result] is seconds, or metres for BRAKE_100_0. [accuracy] is the GPS accuracy in metres during the run. */
data class PerfRun(
    val id: Long, val atMs: Long, val kind: PerfKind, val result: Float, val accuracy: Float, val curve: List<SpeedSample>,
)

interface PerfRepo {
    val runs: Flow<List<PerfRun>>
    suspend fun add(r: PerfRun): Long
}

// ── Wallet: expenses and papers (WS6) ───────────────────────────────────────────────────────────────

/** Fuel is not an expense row: it is read from [FuelRepo] so it is never counted twice. */
enum class ExpenseCategory { MAINTENANCE, WASH, PARKING, FINES, LICENSE, INSURANCE, TOLLS, OTHER }

data class Expense(
    val id: Long, val atMs: Long, val category: ExpenseCategory, val amountEgp: Float, val note: String?, val odometerKm: Float?,
)

enum class DocumentKind { DRIVING_LICENSE, CAR_LICENSE, INSURANCE, INSPECTION, OTHER }

data class CarDocument(
    val id: Long, val kind: DocumentKind, val title: String?, val expiresOnEpochDay: Long, val remindDaysBefore: Int,
)

interface ExpenseRepo {
    val expenses: Flow<List<Expense>>
    suspend fun upsert(e: Expense): Long
    suspend fun delete(id: Long)
}

interface DocumentRepo {
    val documents: Flow<List<CarDocument>>
    suspend fun upsert(d: CarDocument): Long
    suspend fun delete(id: Long)
}

// ── Voice and messages (WS8) ────────────────────────────────────────────────────────────────────────

sealed interface VoiceState {
    data object Idle : VoiceState
    data object Listening : VoiceState
    /** Partial or final words heard so far. */
    data class Heard(val text: String, val final: Boolean) : VoiceState
    /** What was understood and done, in the user's language, for the result card. */
    data class Done(val heard: String, val reply: String) : VoiceState
    /** A risky action (sending a reply) waits for yes or no, by voice on the next turn or by [VoiceSource.answer]. */
    data class Confirm(val heard: String, val question: String) : VoiceState
    data class Failed(val reason: String) : VoiceState
}

interface VoiceSource {
    val state: StateFlow<VoiceState>
    /** Mic level 0..1 for the orb animation. */
    val level: StateFlow<Float>
    /** Push-to-talk: starts one listening turn. */
    fun listen()
    /** Answers a [VoiceState.Confirm] from the screen. */
    fun answer(yes: Boolean)
    fun cancel()
}

data class Msg(
    val key: String, val app: String, val sender: String, val text: String, val atMs: Long,
    val group: Boolean, val canReply: Boolean, val autoReplied: Boolean,
)

interface MessageSource {
    /** Messages received while driving, newest first. */
    val inbox: StateFlow<List<Msg>>
    suspend fun reply(key: String, text: String): Boolean
    fun clear()
}
