package com.learn.channels.moderate.ui

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.learn.channels.moderate.*
import com.learn.channels.ui.common.*

@Composable
fun PipelineTab() {
    val vm = containerViewModel { PipelineViewModel(it.pipeline) }
    val ui by vm.ui.collectAsStateWithLifecycle()
    var workers by remember { mutableIntStateOf(3) }
    var capacity by remember { mutableIntStateOf(2) }

    Section("Order pipeline: producer -> Channel -> workers -> Channel -> aggregator") {
        Text("Workers (fan-out): $workers")
        Slider(value = workers.toFloat(), onValueChange = { workers = it.toInt() }, valueRange = 1f..8f, steps = 6)
        Text("Channel capacity: $capacity" + if (capacity == 0) "  (rendezvous)" else "")
        Slider(value = capacity.toFloat(), onValueChange = { capacity = it.toInt() }, valueRange = 0f..10f, steps = 9)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(onClick = { vm.start(workers, capacity) }) { Text("Process ${vm.totalOrders} orders") }
            OutlinedButton(onClick = vm::cancel) { Text("Cancel") }
        }
    }
    Section("Progress") {
        val p = ui.progress
        LinearProgressIndicator(progress = { (p?.processed ?: 0) / vm.totalOrders.toFloat() }, modifier = Modifier.fillMaxWidth())
        Text("produced=${p?.produced ?: 0} processed=${p?.processed ?: 0} approved=${p?.approved ?: 0}")
        Text("Producer blocked in send(): ${p?.blockedMs ?: 0} ms  <- back-pressure")
        ui.finished?.let { f ->
            Text("Finished in ${f.totalMs} ms", style = MaterialTheme.typography.titleSmall)
            Text("Jobs per worker: " + f.perWorker.toSortedMap().entries.joinToString { "w${it.key}=${it.value}" })
        }
        Text("Experiment: workers=1 vs 8 (throughput). capacity=0 vs 10 (how long the producer waits).", style = MaterialTheme.typography.bodySmall)
    }
}

@Composable
fun LedgerTab() {
    val vm = containerViewModel { LedgerViewModel() }
    val ui by vm.ui.collectAsStateWithLifecycle()
    Section("Actor pattern: one coroutine owns the balance") {
        Text("Balance: ${ui.balance}", style = MaterialTheme.typography.headlineSmall)
        Button(onClick = vm::stressDeposits) { Text("8 workers x 1000 deposits") }
        Button(onClick = vm::overdraw) { Text("5 concurrent withdraw(60)") }
        ui.log.forEach { Text(it, style = MaterialTheme.typography.bodySmall) }
    }
}

@Composable
fun EventsTab() {
    val vm = containerViewModel { EventsViewModel() }
    val strategy by vm.strategy.collectAsStateWithLifecycle()
    val received by vm.received.collectAsStateWithLifecycle()
    val fired by vm.fired.collectAsStateWithLifecycle()
    var collecting by remember { mutableStateOf(false) }
    LaunchedEffect(collecting, strategy) { if (collecting) vm.events().collect { vm.onReceived(it) } }

    Section("One-shot events: Channel vs SharedFlow") {
        OptionGroup("Transport", listOf("MutableSharedFlow (replay = 0)", "Channel(BUFFERED).receiveAsFlow()"), strategy) { vm.setStrategy(it) }
        Row(verticalAlignment = Alignment.CenterVertically) { Switch(checked = collecting, onCheckedChange = { collecting = it }); Spacer(Modifier.width(8.dp)); Text("UI is collecting") }
        Button(onClick = vm::fire) { Text("Fire event from ViewModel") }
        Text("Fired: $fired   Received: ${received.size}", style = MaterialTheme.typography.labelLarge)
        Text("Turn collecting OFF, fire 3 events, turn it ON: Channel delivers 3, SharedFlow delivers 0.")
        received.forEach { Text(it) }
    }
}
