package com.learn.channels.moderate

import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.receiveAsFlow

/** One-shot UI events. Channel buffers while the UI is not collecting; SharedFlow(replay=0) would drop them. */
class EventBus<T>(useChannel: Boolean) {
    private val channel = Channel<T>(Channel.BUFFERED)
    private val shared = MutableSharedFlow<T>()
    private val viaChannel = useChannel
    suspend fun emit(e: T) { if (viaChannel) channel.send(e) else shared.emit(e) }
    val events: Flow<T> = if (useChannel) channel.receiveAsFlow() else shared
}
