package com.learn.channels

import android.app.Application
import com.learn.channels.core.DefaultDispatcherProvider
import com.learn.channels.core.DispatcherProvider
import com.learn.channels.moderate.*

/** Application-scoped object graph (manual DI). */
class AppContainer {
    val dispatchers: DispatcherProvider = DefaultDispatcherProvider()
    val pipeline = OrderPipeline(dispatchers)
}

class App : Application() {
    val container by lazy { AppContainer() }
}
