package dev.caraalink.hub.core.fakes

import dev.caraalink.hub.core.CarDocument
import dev.caraalink.hub.core.DocumentRepo
import dev.caraalink.hub.core.DriveEvent
import dev.caraalink.hub.core.DriveEventRepo
import dev.caraalink.hub.core.Expense
import dev.caraalink.hub.core.ExpenseRepo
import dev.caraalink.hub.core.Hazard
import dev.caraalink.hub.core.HazardRepo
import dev.caraalink.hub.core.HazardSource
import dev.caraalink.hub.core.MessageSource
import dev.caraalink.hub.core.MotionEvent
import dev.caraalink.hub.core.MotionEvents
import dev.caraalink.hub.core.Msg
import dev.caraalink.hub.core.PerfRepo
import dev.caraalink.hub.core.PerfRun
import dev.caraalink.hub.core.RoadSource
import dev.caraalink.hub.core.RoadState
import dev.caraalink.hub.core.VoiceSource
import dev.caraalink.hub.core.VoiceState
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import dev.caraalink.hub.core.DocumentKind
import dev.caraalink.hub.core.DriveEventKind
import dev.caraalink.hub.core.ExpenseCategory
import dev.caraalink.hub.core.PerfKind
import dev.caraalink.hub.core.SpeedSample
import java.time.Clock
import java.time.LocalDate
import kotlin.math.exp
import kotlin.math.ln

private const val WS6_HOUR = 3_600_000L
private const val WS6_DAY = 24 * WS6_HOUR

// v3 fakes (WS0b): quiet defaults so every screen renders before its workstream lands. Owners may give
// theirs sample data in their own PR (only this file, only their class).

class FakeRoadSource : RoadSource {
    val state = MutableStateFlow(RoadState())
    override val road: StateFlow<RoadState> = state.asStateFlow()
    override suspend fun addCameraHere(): Long? = null
    override suspend fun undoAddCamera(id: Long) = Unit
    override suspend fun notABump(id: Long) = Unit
    override fun snoozeFatigue() = Unit
    override fun dismissFatigue() = Unit
}

class FakeMotionEvents : MotionEvents {
    val flow = MutableSharedFlow<MotionEvent>(extraBufferCapacity = 16)
    val mountedState = MutableStateFlow(true)
    override val events = flow.asSharedFlow()
    override val mounted: StateFlow<Boolean> = mountedState.asStateFlow()
}

class FakeHazardRepo : HazardRepo {
    private val list = MutableStateFlow<List<Hazard>>(emptyList())
    private var nextId = 1L
    override val all: Flow<List<Hazard>> = list
    override suspend fun upsert(h: Hazard): Long {
        val id = if (h.id == 0L) nextId++ else h.id
        list.update { old -> old.filter { it.id != id } + h.copy(id = id) }
        return id
    }
    override suspend fun delete(id: Long) = list.update { old -> old.filter { it.id != id } }
    override suspend fun replaceOsm(hazards: List<Hazard>) = list.update { old ->
        old.filter { it.source != HazardSource.OSM } + hazards.map { it.copy(id = nextId++, source = HazardSource.OSM) }
    }
}

/** WS6 sample spend: November's service, wash, parking and a fine; this week's wash and parking. */
class FakeExpenseRepo(clock: Clock = Clock.systemUTC()) : ExpenseRepo {
    private val now = clock.millis()
    private val list = MutableStateFlow(
        listOf(
            Expense(1, now - 2 * WS6_DAY, ExpenseCategory.WASH, 150f, null, null),
            Expense(2, now - WS6_DAY - 5 * WS6_HOUR, ExpenseCategory.PARKING, 40f, null, null),
            Expense(3, now - 15 * WS6_DAY, ExpenseCategory.MAINTENANCE, 950f, "تيل فرامل", null),
            Expense(4, now - 23 * WS6_DAY, ExpenseCategory.FINES, 200f, null, null),
            Expense(5, now - 27 * WS6_DAY, ExpenseCategory.WASH, 120f, null, null),
            Expense(6, now - 20 * WS6_DAY, ExpenseCategory.PARKING, 280f, null, null),
        ),
    )
    private var nextId = 7L
    override val expenses: Flow<List<Expense>> = list
    override suspend fun upsert(e: Expense): Long {
        val id = if (e.id == 0L) nextId++ else e.id
        list.update { old -> (old.filter { it.id != id } + e.copy(id = id)).sortedByDescending { it.atMs } }
        return id
    }
    override suspend fun delete(id: Long) = list.update { old -> old.filter { it.id != id } }
}

/** WS6 sample papers: insurance in 9 days, car licence in 42, driving licence next autumn. */
class FakeDocumentRepo(clock: Clock = Clock.systemUTC()) : DocumentRepo {
    private val today = LocalDate.now(clock).toEpochDay()
    private val list = MutableStateFlow(
        listOf(
            CarDocument(1, DocumentKind.INSURANCE, null, today + 9, 14),
            CarDocument(2, DocumentKind.CAR_LICENSE, null, today + 42, 30),
            CarDocument(3, DocumentKind.DRIVING_LICENSE, null, today + 300, 30),
        ),
    )
    private var nextId = 4L
    override val documents: Flow<List<CarDocument>> = list
    override suspend fun upsert(d: CarDocument): Long {
        val id = if (d.id == 0L) nextId++ else d.id
        list.update { old -> (old.filter { it.id != id } + d.copy(id = id)).sortedBy { it.expiresOnEpochDay } }
        return id
    }
    override suspend fun delete(id: Long) = list.update { old -> old.filter { it.id != id } }
}

class FakeVoiceSource : VoiceSource {
    val stateFlow = MutableStateFlow<VoiceState>(VoiceState.Idle)
    override val state: StateFlow<VoiceState> = stateFlow.asStateFlow()
    val levelFlow = MutableStateFlow(0f)
    override val level: StateFlow<Float> = levelFlow.asStateFlow()
    override fun listen() { stateFlow.value = VoiceState.Listening }
    override fun answer(yes: Boolean) { stateFlow.value = VoiceState.Idle }
    override fun cancel() { stateFlow.value = VoiceState.Idle }
}

class FakeMessageSource : MessageSource {
    val list = MutableStateFlow<List<Msg>>(emptyList())
    override val inbox: StateFlow<List<Msg>> = list.asStateFlow()
    override suspend fun reply(key: String, text: String): Boolean = list.value.any { it.key == key && it.canReply }
    override fun clear() { list.value = emptyList() }
}

/** WS6 sample events: a few hard brakes and starts and some time over the limit in the last weeks. */
class FakeDriveEventRepo(clock: Clock = Clock.systemUTC()) : DriveEventRepo {
    private val now = clock.millis()
    private val list = MutableStateFlow(
        listOf(
            DriveEvent(1, now - 8 * WS6_DAY + WS6_HOUR, DriveEventKind.OVER_LIMIT, 240f, null, null),
            DriveEvent(2, now - 8 * WS6_DAY + 2 * WS6_HOUR, DriveEventKind.HARD_BRAKE, 12.5f, null, null),
            DriveEvent(3, now - WS6_DAY - 3 * WS6_HOUR + 600_000, DriveEventKind.HARD_ACCEL, 9.8f, null, null),
            DriveEvent(4, now - 8 * WS6_HOUR + 1_200_000, DriveEventKind.HARD_BRAKE, 11.4f, null, null),
            DriveEvent(5, now - 8 * WS6_HOUR + 1_800_000, DriveEventKind.OVER_LIMIT, 45f, null, null),
        ),
    )
    private var nextId = 6L
    override fun since(fromMs: Long): Flow<List<DriveEvent>> = list.map { all -> all.filter { it.atMs >= fromMs } }
    override suspend fun add(e: DriveEvent): Long {
        val id = nextId++
        list.update { old -> (old + e.copy(id = id)).sortedBy { it.atMs } }
        return id
    }
}

/** WS6 sample runs: today's 0-100 in 11.4 s against a best of 11.1, plus one of each other run. */
class FakePerfRepo(clock: Clock = Clock.systemUTC()) : PerfRepo {
    private val now = clock.millis()
    private val list = MutableStateFlow(
        listOf(
            PerfRun(5, now - 2 * WS6_HOUR, PerfKind.ZERO_100, 11.4f, 0.3f, launchCurve(11.4f, wobble = true)),
            PerfRun(4, now - 3 * WS6_DAY, PerfKind.BRAKE_100_0, 41f, 4f, brakeCurve(3.4f)),
            PerfRun(3, now - 6 * WS6_DAY, PerfKind.QUARTER_MILE_400M, 18.2f, 0.3f, launchCurve(18.2f, top = 128f)),
            PerfRun(2, now - 6 * WS6_DAY, PerfKind.MID_80_120, 8.9f, 0.3f, midCurve(8.9f)),
            PerfRun(1, now - 14 * WS6_DAY, PerfKind.ZERO_100, 11.1f, 0.3f, launchCurve(11.1f)),
        ),
    )
    private var nextId = 6L
    override val runs: Flow<List<PerfRun>> = list
    override suspend fun add(r: PerfRun): Long {
        val id = nextId++
        list.update { old -> (old + r.copy(id = id)).sortedByDescending { it.atMs } }
        return id
    }

    private companion object {
        /** v(t) = vMax·(1 − e^(−t/τ)) reaching [top] at [sec]; 1 Hz points like the GPS, the last one exact. */
        fun launchCurve(sec: Float, top: Float = 100f, wobble: Boolean = false): List<SpeedSample> {
            val vMax = 160.0
            val tau = -sec / ln(1 - top / vMax)
            val pts = (0..sec.toInt()).map { t ->
                val w = if (wobble && t in 2..4) -1.5 else 0.0
                SpeedSample(t * 1000L, (vMax * (1 - exp(-t / tau)) + w).toFloat())
            }
            return pts + SpeedSample((sec * 1000).toLong(), top)
        }

        fun midCurve(sec: Float): List<SpeedSample> =
            (0..sec.toInt()).map { SpeedSample(it * 1000L, 80f + 40f * it / sec) } + SpeedSample((sec * 1000).toLong(), 120f)

        fun brakeCurve(sec: Float): List<SpeedSample> =
            (0..sec.toInt()).map { SpeedSample(it * 1000L, 100f * (1 - it / sec)) } + SpeedSample((sec * 1000).toLong(), 0f)
    }
}
