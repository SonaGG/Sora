@file:OptIn(ObsoleteWorkersApi::class, ExperimentalNativeApi::class, NativeRuntimeApi::class)

package workers

import kotlin.concurrent.AtomicInt
import kotlin.experimental.ExperimentalNativeApi
import kotlin.native.concurrent.ObsoleteWorkersApi
import kotlin.native.concurrent.TransferMode
import kotlin.native.concurrent.Worker
import kotlin.native.ref.WeakReference
import kotlin.native.runtime.GC
import kotlin.native.runtime.NativeRuntimeApi

fun tree(depth: Int): Node = if (depth == 0) Node(null, null) else Node(tree(depth - 1), tree(depth - 1))

fun unheld(): WeakReference<Node> = WeakReference(tree(3))

fun abandon() = repeat(10) { Resource() }

fun compute(workers: List<Worker>) {
    val sums = workers.map { worker ->
        worker.execute(TransferMode.SAFE, { 7 }) { depth -> (1..20).sumOf { tree(depth).count() } }
    }
    println(sums.map { it.result })
    println(workers.map { it.execute(TransferMode.SAFE, {}) { Slow.value } }.map { it.result }.distinct())
    println(Shared.creations.value)
    println(workers[1].name)
}

fun queue(workers: List<Worker>) {
    val counter = AtomicInt(0)
    for (worker in workers) repeat(200) { worker.executeAfter(0) { counter.incrementAndGet() } }
    workers[0].executeAfter(20_000) { counter.addAndGet(10_000) }
    workers.forEach { it.requestTermination().result }
    println(counter.value)
}

fun fail(terminated: Worker) {
    val worker = Worker.start(errorReporting = false)
    println(runCatching { worker.execute(TransferMode.SAFE, {}) { error("rejected") }.result }.isFailure)
    println(runCatching { terminated.execute(TransferMode.SAFE, {}) { 1 }.result }.exceptionOrNull()?.message)
    worker.requestTermination().result
}

fun collect() {
    val held = tree(2)
    val strong = WeakReference(held)
    val weak = unheld()
    GC.collect()
    println("${strong.get() === held} ${weak.get()} ${held.count()}")
    abandon()
    repeat(2) { GC.collect() }
    println(Shared.cleanups.value)
}

fun main() {
    val workers = List(4) { Worker.start(name = "worker $it") }
    compute(workers)
    println((1..500).count { !Contention(workers.size).isEvaluatedOnce(workers) })
    queue(workers)
    fail(workers[0])
    collect()
}
