package com.learn.channels.moderate

import com.learn.channels.core.DispatcherProvider
import kotlinx.coroutines.*
import kotlinx.coroutines.channels.*
import kotlinx.coroutines.flow.*

data class Order(val id: Int, val amountCents: Long)
data class OrderResult(val orderId: Int, val approved: Boolean, val workerId: Int)

sealed interface PipelineEvent {
    data class Progress(val produced: Int, val processed: Int, val approved: Int, val blockedMs: Long) : PipelineEvent
    data class Finished(val totalMs: Long, val perWorker: Map<Int, Int>, val blockedMs: Long) : PipelineEvent
}

/**
 * Producer -> [jobs channel] -> N workers (fan-out) -> [results channel] -> aggregator (fan-in).
 * Channel capacity controls back-pressure; blockedMs = how long the producer was suspended inside send().
 */
class OrderPipeline(private val dispatchers: DispatcherProvider) {
    fun run(orders: Int, workers: Int, capacity: Int, workMs: Long = 120): Flow<PipelineEvent> = channelFlow {
        val t0 = System.currentTimeMillis()
        val jobs = Channel<Order>(capacity)
        val results = Channel<OrderResult>(capacity)
        var produced = 0; var processed = 0; var approved = 0; var blocked = 0L
        val perWorker = HashMap<Int, Int>()

        val producer = launch {
            for (i in 1..orders) {
                val s = System.currentTimeMillis(); jobs.send(Order(i, i * 100L)); blocked += System.currentTimeMillis() - s
                produced++
            }
            jobs.close()                           // tells workers: no more work
        }
        val pool = (1..workers).map { w ->
            launch(dispatchers.default) {
                for (o in jobs) { delay(workMs); results.send(OrderResult(o.id, o.amountCents < 50_000, w)) }
            }
        }
        launch { pool.joinAll(); results.close() } // close results only after ALL workers finished

        for (r in results) {                      // aggregator = single consumer, no locks needed
            processed++; if (r.approved) approved++
            perWorker.merge(r.workerId, 1, Int::plus)
            send(PipelineEvent.Progress(produced, processed, approved, blocked))
        }
        producer.join()
        send(PipelineEvent.Finished(System.currentTimeMillis() - t0, perWorker.toMap(), blocked))
    }
}

/** Actor pattern: state confined to ONE coroutine; everyone else sends messages. */
class LedgerActor(scope: CoroutineScope) {
    private sealed interface Msg {
        class Deposit(val cents: Long) : Msg
        class Withdraw(val cents: Long, val reply: CompletableDeferred<Boolean>) : Msg
        class Balance(val reply: CompletableDeferred<Long>) : Msg
    }
    private val inbox = Channel<Msg>(Channel.UNLIMITED)
    init {
        scope.launch {
            var balance = 0L
            for (m in inbox) when (m) {
                is Msg.Deposit -> balance += m.cents
                is Msg.Withdraw -> if (balance >= m.cents) { balance -= m.cents; m.reply.complete(true) } else m.reply.complete(false)
                is Msg.Balance -> m.reply.complete(balance)
            }
        }
    }
    suspend fun deposit(c: Long) = inbox.send(Msg.Deposit(c))
    suspend fun withdraw(c: Long): Boolean { val r = CompletableDeferred<Boolean>(); inbox.send(Msg.Withdraw(c, r)); return r.await() }
    suspend fun balance(): Long { val r = CompletableDeferred<Long>(); inbox.send(Msg.Balance(r)); return r.await() }
    fun close() = inbox.close()
}
