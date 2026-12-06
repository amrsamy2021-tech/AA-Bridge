package dev.caraalink.hub.core.fakes

import dev.caraalink.hub.core.CarDocument
import dev.caraalink.hub.core.DocumentRepo
import dev.caraalink.hub.core.Expense
import dev.caraalink.hub.core.ExpenseRepo
import dev.caraalink.hub.core.Hazard
import dev.caraalink.hub.core.HazardRepo
import dev.caraalink.hub.core.HazardSource
import dev.caraalink.hub.core.MessageSource
import dev.caraalink.hub.core.MotionEvent
import dev.caraalink.hub.core.MotionEvents
import dev.caraalink.hub.core.Msg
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
import kotlinx.coroutines.flow.update

// v3 fakes (WS0b): quiet defaults so every screen renders before its workstream lands. Owners may give
// theirs sample data in their own PR (only this file, only their class).

class FakeRoadSource : RoadSource {
    val state = MutableStateFlow(RoadState())
    override val road: StateFlow<RoadState> = state.asStateFlow()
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

class FakeExpenseRepo : ExpenseRepo {
    private val list = MutableStateFlow<List<Expense>>(emptyList())
    private var nextId = 1L
    override val expenses: Flow<List<Expense>> = list
    override suspend fun upsert(e: Expense): Long {
        val id = if (e.id == 0L) nextId++ else e.id
        list.update { old -> (old.filter { it.id != id } + e.copy(id = id)).sortedByDescending { it.atMs } }
        return id
    }
    override suspend fun delete(id: Long) = list.update { old -> old.filter { it.id != id } }
}

class FakeDocumentRepo : DocumentRepo {
    private val list = MutableStateFlow<List<CarDocument>>(emptyList())
    private var nextId = 1L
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
    override fun listen() { stateFlow.value = VoiceState.Listening }
    override fun cancel() { stateFlow.value = VoiceState.Idle }
}

class FakeMessageSource : MessageSource {
    val list = MutableStateFlow<List<Msg>>(emptyList())
    override val inbox: StateFlow<List<Msg>> = list.asStateFlow()
    override suspend fun reply(key: String, text: String): Boolean = list.value.any { it.key == key && it.canReply }
    override fun clear() { list.value = emptyList() }
}
