package com.learn.channels.core

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

/** Collects timestamped, thread-tagged lines so every scenario shows WHAT ran, WHEN and ON WHICH THREAD. */
class ConsoleLogger {
    private val _lines = MutableStateFlow<List<String>>(emptyList())
    val lines: StateFlow<List<String>> = _lines.asStateFlow()
    @Volatile private var t0 = System.currentTimeMillis()

    fun clear() { t0 = System.currentTimeMillis(); _lines.value = emptyList() }

    fun log(message: String) {
        val elapsed = System.currentTimeMillis() - t0
        val thread = Thread.currentThread().name.take(26)
        _lines.update { it + "[%5d ms][%s] %s".format(elapsed, thread, message) }
    }
}

/** One runnable experiment. Several variants let you compare "broken" vs "fixed" behaviour side by side. */
class Variant(val label: String, val run: suspend (ConsoleLogger) -> Unit)

class Scenario(
    val id: String,
    val title: String,
    val concept: String,   // what this teaches
    val tryThis: String,   // "change this line and observe" instructions
    val variants: List<Variant>
)
