@file:OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class, kotlinx.coroutines.ObsoleteCoroutinesApi::class)
package com.learn.channels.core

import kotlinx.coroutines.*
import kotlinx.coroutines.channels.*
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.selects.select
import kotlin.system.measureTimeMillis

object ChannelScenarios {

    val all: List<Scenario> = listOf(
        rendezvous(), capacities(), conflatedAndOverflow(), closeVsCancel(), producerConsumer(),
        fanOut(), fanIn(), selectDemo(), actorPattern(), flowBridges(), undelivered(), trySendReceive(), pipeline()
    )

    private fun rendezvous() = Scenario("rendezvous", "1. Rendezvous channel (capacity 0)",
        "send() suspends until a receiver takes the element (a hand-off). No buffering: producer and consumer run in lock-step.",
        "Give the Channel a capacity of 2 and see send() return immediately for the first two.",
        listOf(Variant("A: lock-step") { log ->
            val ch = Channel<Int>()
            coroutineScope {
                launch { for (i in 1..3) { log.log("sending $i"); ch.send(i); log.log("sent $i") }; ch.close() }
                launch { for (x in ch) { log.log("received $x"); delay(200) } }
            }
        }))

    private fun capacities() = Scenario("capacity", "2. Capacity: RENDEZVOUS, BUFFERED(64), fixed N, UNLIMITED",
        "Fixed capacity: send suspends when full (back-pressure). UNLIMITED never suspends -> can exhaust memory if the consumer is slow.",
        "Change capacity to 1, 3, UNLIMITED and compare when 'sent' lines appear.",
        listOf(
            Variant("A: capacity 2") { log -> run(log, Channel<Int>(2)) },
            Variant("B: UNLIMITED") { log -> run(log, Channel<Int>(Channel.UNLIMITED)) }
        ))
    private suspend fun run(log: ConsoleLogger, ch: Channel<Int>) = coroutineScope {
        launch { for (i in 1..5) { ch.send(i); log.log("sent $i") }; ch.close() }
        launch { delay(300); for (x in ch) { log.log("received $x"); delay(100) } }
    }

    private fun conflatedAndOverflow() = Scenario("conflated", "3. CONFLATED and BufferOverflow",
        "CONFLATED keeps only the latest element (like StateFlow without equality). Channel(capacity, onBufferOverflow = DROP_OLDEST/DROP_LATEST) never suspends the sender.",
        "Switch DROP_OLDEST to DROP_LATEST to keep the FIRST elements instead.",
        listOf(
            Variant("A: CONFLATED") { log ->
                val ch = Channel<Int>(Channel.CONFLATED); for (i in 1..5) ch.send(i); log.log("receiver gets ${ch.receive()} (only the latest)")
            },
            Variant("B: capacity 2 DROP_OLDEST") { log ->
                val ch = Channel<Int>(2, BufferOverflow.DROP_OLDEST); for (i in 1..5) ch.send(i); ch.close(); log.log("received=" + ch.toList())
            },
            Variant("C: capacity 2 DROP_LATEST") { log ->
                val ch = Channel<Int>(2, BufferOverflow.DROP_LATEST); for (i in 1..5) ch.send(i); ch.close(); log.log("received=" + ch.toList())
            }
        ))

    private fun closeVsCancel() = Scenario("close_cancel", "4. close() vs cancel()",
        "close(): no more sends, but buffered elements are still delivered; receivers finish normally. cancel(): drops buffered elements and fails receivers with CancellationException.",
        "Call cancel() instead of close() and see the buffered elements disappear.",
        listOf(
            Variant("A: close() drains buffer") { log ->
                val ch = Channel<Int>(3); ch.send(1); ch.send(2); ch.close()
                log.log("isClosedForSend=${ch.isClosedForSend} isClosedForReceive=${ch.isClosedForReceive}")
                for (x in ch) log.log("drained $x"); log.log("after drain isClosedForReceive=${ch.isClosedForReceive}")
            },
            Variant("B: cancel() discards") { log ->
                val ch = Channel<Int>(3); ch.send(1); ch.send(2); ch.cancel()
                try { ch.receive() } catch (e: CancellationException) { log.log("receive failed: ${e::class.simpleName}") }
            },
            Variant("C: send after close") { log ->
                val ch = Channel<Int>(1); ch.close()
                try { ch.send(1) } catch (e: ClosedSendChannelException) { log.log("ClosedSendChannelException") }
            }
        ))

    private fun CoroutineScope.numbersProducer(n: Int) = produce(capacity = 2) { for (i in 1..n) { delay(50); send(i) } }

    private fun producerConsumer() = Scenario("prodcons", "5. produce{} builder",
        "produce{} creates a ReceiveChannel, launches the producer coroutine, and closes the channel when the block completes. Cancelling the consumer scope cancels the producer.",
        "Break out of the loop early and see the producer cancelled (no leak).",
        listOf(Variant("A: produce + consume") { log ->
            coroutineScope { val p = numbersProducer(5); for (x in p) { log.log("got $x"); if (x == 3) { log.log("stopping early"); p.cancel(); break } } }
        }))

    private fun fanOut() = Scenario("fanout", "6. Fan-out: many workers, one channel",
        "Each element goes to exactly ONE receiver (work distribution). Use `for (x in ch)` in every worker so closing the channel ends them all.",
        "Change workers from 3 to 1 and compare total time.",
        listOf(Variant("A: 3 workers, 9 jobs x 200ms") { log ->
            val jobs = Channel<Int>(); val t = System.currentTimeMillis()
            coroutineScope {
                repeat(3) { w -> launch { for (j in jobs) { log.log("worker$w took job $j"); delay(200) } } }
                for (j in 1..9) jobs.send(j); jobs.close()
            }
            log.log("total ${System.currentTimeMillis() - t} ms")
        }))

    private fun fanIn() = Scenario("fanin", "7. Fan-in: many producers, one channel",
        "Several producers send into the same channel; one consumer processes them. Close the channel only after ALL producers finish.",
        "Close the channel inside one producer to see the others fail with ClosedSendChannelException.",
        listOf(Variant("A: 2 producers one consumer") { log ->
            val ch = Channel<String>()
            coroutineScope {
                val producers = listOf("A" to 100L, "B" to 150L).map { (n, d) -> launch { repeat(3) { i -> delay(d); ch.send("$n$i") } } }
                launch { producers.joinAll(); ch.close() }
                for (m in ch) log.log("consumer got $m")
            }
        }))

    private fun selectDemo() = Scenario("select", "8. select{}: first channel wins",
        "select waits on multiple suspending operations and picks the first ready one. Used for timeouts, racing sources, priority queues.",
        "Change delays so the slow channel wins.",
        listOf(Variant("A: race two sources") { log ->
            coroutineScope {
                val fast = produce { delay(100); send("fast") }
                val slow = produce { delay(300); send("slow") }
                val winner = select<String> { fast.onReceive { it }; slow.onReceive { it } }
                log.log("winner=$winner"); coroutineContext.cancelChildren()
            }
        }))

    private sealed interface Cmd { class Add(val n: Int) : Cmd; class Get(val reply: CompletableDeferred<Int>) : Cmd }

    private fun actorPattern() = Scenario("actor", "9. Actor pattern: serialise state mutation with a channel",
        "Instead of locking, funnel all commands through one channel processed by ONE coroutine; state is confined without Mutex. Replies use CompletableDeferred.",
        "Compare with the Mutex/Atomic scenario in the Coroutines project; same correctness, different style.",
        listOf(Variant("A: counter actor, 8 x 5000 adds") { log ->
            coroutineScope {
                val inbox = Channel<Cmd>(Channel.UNLIMITED)
                val actor = launch { var c = 0; for (cmd in inbox) when (cmd) { is Cmd.Add -> c += cmd.n; is Cmd.Get -> cmd.reply.complete(c) } }
                withContext(Dispatchers.Default) { coroutineScope { repeat(8) { launch { repeat(5000) { inbox.send(Cmd.Add(1)) } } } } }
                val reply = CompletableDeferred<Int>(); inbox.send(Cmd.Get(reply))
                log.log("expected 40000 got ${reply.await()}"); inbox.close(); actor.join()
            }
        }))

    private fun flowBridges() = Scenario("flow_bridge", "10. Channel <-> Flow: receiveAsFlow vs consumeAsFlow",
        "receiveAsFlow() can be collected multiple times (fan-out between collectors). consumeAsFlow() allows ONE collection and cancels the channel afterwards.",
        "Collect twice in B to see IllegalStateException.",
        listOf(
            Variant("A: receiveAsFlow twice") { log ->
                val ch = Channel<Int>(Channel.UNLIMITED); (1..4).forEach { ch.trySend(it) }; ch.close()
                val f = ch.receiveAsFlow(); log.log("first collection takes 2: " + f.take(2).toList()); log.log("second collection continues: " + f.toList())
            },
            Variant("B: consumeAsFlow twice (fails)") { log ->
                val ch = Channel<Int>(Channel.UNLIMITED); (1..4).forEach { ch.trySend(it) }; ch.close()
                val f = ch.consumeAsFlow(); log.log("first: " + f.take(2).toList())
                try { log.log("second: " + f.toList()) } catch (e: Exception) { log.log("failed: ${e::class.simpleName}: ${e.message?.take(60)}") }
            }
        ))

    private fun undelivered() = Scenario("undelivered", "11. onUndeliveredElement - resource cleanup",
        "If a receiver is cancelled or the channel is cancelled while elements are buffered, those elements are lost. onUndeliveredElement lets you close resources (files, bitmaps).",
        "Remove the lambda and see leaked resources.",
        listOf(Variant("A: cancel with buffered items") { log ->
            val ch = Channel<String>(3, onUndeliveredElement = { log.log("releasing undelivered resource '$it'") })
            ch.send("img1"); ch.send("img2"); ch.cancel()
        }))

    private fun trySendReceive() = Scenario("trysend", "12. trySend / tryReceive from non-suspending code",
        "trySend returns ChannelResult (success/closed/failed) - safe from callbacks. tryReceive polls without suspending.",
        "Fill the buffer to see isFailure.",
        listOf(Variant("A: results") { log ->
            val ch = Channel<Int>(1)
            log.log("trySend(1)=${ch.trySend(1).isSuccess}"); log.log("trySend(2) failed=${ch.trySend(2).isFailure} (buffer full)")
            log.log("tryReceive=${ch.tryReceive().getOrNull()}"); log.log("tryReceive again=${ch.tryReceive().getOrNull()}")
        }))

    private fun pipeline() = Scenario("pipeline", "13. Pipeline: stage -> stage -> stage",
        "Chain produce{} stages (generate -> square -> filter). Back-pressure propagates through suspension; cancel the last stage to stop all.",
        "Increase stage capacity to see more concurrency/buffering.",
        listOf(Variant("A: numbers -> square -> even") { log ->
            coroutineScope {
                val nums = produce { for (i in 1..6) send(i) }
                val sq = produce { for (x in nums) send(x * x) }
                val ev = produce { for (x in sq) if (x % 2 == 0) send(x) }
                for (x in ev) log.log("pipeline out $x")
            }
        }))
}
