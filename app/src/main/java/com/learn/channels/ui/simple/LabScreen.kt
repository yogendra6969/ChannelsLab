package com.learn.channels.ui.simple

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import com.learn.channels.core.ConsoleLogger
import com.learn.channels.core.Scenario
import com.learn.channels.core.Variant
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/** Runs one variant at a time inside viewModelScope. Rotating the screen does NOT cancel a running experiment. */
class LabViewModel : ViewModel() {
    val logger = ConsoleLogger()
    private val _running = MutableStateFlow(false)
    val running: StateFlow<Boolean> = _running.asStateFlow()
    private var job: Job? = null

    fun run(variant: Variant) {
        val previous = job
        job = viewModelScope.launch {
            previous?.cancelAndJoin()          // never overlap two experiments
            logger.clear()
            _running.value = true
            logger.log("RUN: ${variant.label}")
            try {
                variant.run(logger)
                logger.log("DONE")
            } catch (e: CancellationException) {
                logger.log("CANCELLED: ${e.message}")
                throw e                          // always rethrow cancellation
            } catch (e: Throwable) {
                logger.log("UNCAUGHT: $e")
            } finally {
                _running.value = false
            }
        }
    }

    fun stop() { job?.cancel() }
    fun clear() = logger.clear()
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LabScreen(title: String, scenarios: List<Scenario>, onBack: () -> Unit, vm: LabViewModel = viewModel()) {
    val lines by vm.logger.lines.collectAsStateWithLifecycle()
    val running by vm.running.collectAsStateWithLifecycle()
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(title) },
                navigationIcon = { TextButton(onClick = onBack) { Text("Back") } },
                actions = { if (running) TextButton(onClick = vm::stop) { Text("Stop") } }
            )
        }
    ) { pad ->
        Column(Modifier.padding(pad).fillMaxSize()) {
            LazyColumn(
                Modifier.weight(1f),
                contentPadding = PaddingValues(12.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                items(scenarios, key = { it.id }) { s -> ScenarioCard(s, running, vm::run) }
            }
            Console(lines, onClear = vm::clear)
        }
    }
}

@Composable
private fun ScenarioCard(s: Scenario, running: Boolean, onRun: (Variant) -> Unit) {
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(s.title, style = MaterialTheme.typography.titleMedium)
            Text(s.concept, style = MaterialTheme.typography.bodyMedium)
            Text("Try this: " + s.tryThis, style = MaterialTheme.typography.bodySmall, fontStyle = FontStyle.Italic)
            s.variants.forEach { v ->
                OutlinedButton(onClick = { onRun(v) }, Modifier.fillMaxWidth()) { Text(v.label) }
            }
        }
    }
}

@Composable
private fun Console(lines: List<String>, onClear: () -> Unit) {
    val state = rememberLazyListState()
    LaunchedEffect(lines.size) { if (lines.isNotEmpty()) state.animateScrollToItem(lines.lastIndex) }
    Card(Modifier.fillMaxWidth().height(240.dp).padding(8.dp)) {
        Column(Modifier.padding(8.dp)) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text("Console (time | thread | message)", style = MaterialTheme.typography.labelMedium)
                TextButton(onClick = onClear) { Text("Clear") }
            }
            LazyColumn(state = state) {
                items(lines) { Text(it, fontFamily = FontFamily.Monospace, fontSize = 11.sp, lineHeight = 14.sp) }
            }
        }
    }
}
