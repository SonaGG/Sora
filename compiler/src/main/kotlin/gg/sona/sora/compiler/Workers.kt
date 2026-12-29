package gg.sona.sora.compiler

import gg.sona.sora.lower.Parallelism
import java.util.concurrent.ExecutionException
import java.util.concurrent.PriorityBlockingQueue
import java.util.concurrent.ThreadPoolExecutor
import java.util.concurrent.TimeUnit

internal object Workers : Parallelism {
    private const val STACK_SIZE = 64L * 1024 * 1024
    private const val CHUNKS = 4
    private const val IDLE_SECONDS = 30L
    private val count = Runtime.getRuntime().availableProcessors()
    private val executor = ThreadPoolExecutor(count, count, IDLE_SECONDS, TimeUnit.SECONDS, PriorityBlockingQueue()) { task ->
        Thread.ofPlatform().daemon().name("sora-worker").stackSize(STACK_SIZE).unstarted(task)
    }.apply { allowCoreThreadTimeOut(true) }

    override fun forEach(count: Int, action: (Int) -> Unit) {
        val chunk = maxOf(count / (this.count * CHUNKS), 1)
        map((0..<count step chunk).toList(), { 0 }) { start -> for (index in start..<minOf(start + chunk, count)) action(index) }
    }

    fun <T, R> map(items: List<T>, weight: (T) -> Long, action: (T) -> R): List<R> {
        if (items.size == 1) return items.map(action)
        val tasks = items.map { item -> WorkerTask(weight(item)) { action(item) } }
        tasks.forEach(executor::execute)
        try {
            return tasks.map(WorkerTask<R>::get)
        } catch (failure: ExecutionException) {
            throw failure.cause ?: failure
        } finally {
            tasks.forEach { it.cancel(false) }
        }
    }
}
