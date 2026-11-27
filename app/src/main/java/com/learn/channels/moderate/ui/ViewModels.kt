package com.learn.channels.moderate.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.*
import com.learn.channels.moderate.*

// ------------------------------------------------------------------ Pipeline (fan-out / fan-in / back-pressure)
data class PipelineUi(
    val running: Boolean = false,
    val progress: PipelineEvent.Progress? = null,
    val finished: PipelineEvent.Finished? = null
)

class PipelineViewModel(private val pipeline: OrderPipeline) : ViewModel() {
    val totalOrders = 30
    private val _ui = MutableStateFlow(PipelineUi())
    val ui: StateFlow<PipelineUi> = _ui.asStateFlow()
    private var job: Job? = null

    fun start(workers: Int, capacity: Int) {
        job?.cancel()
        job = viewModelScope.launch {
            _ui.value = PipelineUi(running = true)
            pipeline.run(totalOrders, workers, capacity).collect { e ->
                _ui.update {
                    when (e) {
                        is PipelineEvent.Progress -> it.copy(progress = e)
                        is PipelineEvent.Finished -> it.copy(finished = e, running = false)
                    }
                }
            }
            _ui.update { it.copy(running = false) }
        }
    }

    fun cancel() { job?.cancel(); _ui.update { it.copy(running = false) } }
}

// ------------------------------------------------------------------ Actor ledger
data class LedgerUi(val balance: Long = 0, val log: List<String> = emptyList())

class LedgerViewModel : ViewModel() {
    private val actor = LedgerActor(viewModelScope)        // actor dies with the ViewModel
    private val _ui = MutableStateFlow(LedgerUi())
    val ui: StateFlow<LedgerUi> = _ui.asStateFlow()

    private suspend fun note(text: String) { _ui.update { LedgerUi(actor.balance(), listOf(text) + it.log) } }

    fun stressDeposits() {
        viewModelScope.launch {
            withContext(Dispatchers.Default) { coroutineScope { repeat(8) { launch { repeat(1_000) { actor.deposit(1) } } } } }
            note("8 workers x 1000 deposits of 1 -> no lost updates, no Mutex")
        }
    }

    fun overdraw() {
        viewModelScope.launch {
            val before = actor.balance()
            val ok = withContext(Dispatchers.Default) { (1..5).map { async { actor.withdraw(60) } }.awaitAll().count { it } }
            note("5 concurrent withdraw(60) with balance $before -> $ok succeeded (never overdrawn)")
        }
    }
}

// ------------------------------------------------------------------ One-shot events (same demo as Flow project)
class EventsViewModel : ViewModel() {
    private var bus = EventBus<String>(useChannel = true)
    private val _strategy = MutableStateFlow(1)           // 0 = SharedFlow, 1 = Channel
    val strategy: StateFlow<Int> = _strategy.asStateFlow()
    private val _received = MutableStateFlow<List<String>>(emptyList())
    val received: StateFlow<List<String>> = _received.asStateFlow()
    private val _fired = MutableStateFlow(0)
    val fired: StateFlow<Int> = _fired.asStateFlow()

    fun setStrategy(i: Int) {
        bus = EventBus(useChannel = i == 1)
        _received.value = emptyList(); _fired.value = 0
        _strategy.value = i
    }
    fun events(): Flow<String> = bus.events
    fun onReceived(e: String) { _received.update { it + e } }
    fun fire() {
        val n = _fired.updateAndGet { it + 1 }
        viewModelScope.launch { bus.emit("Event #$n") }
    }
}
