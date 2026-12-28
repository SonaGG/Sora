package gg.sona.sora.compiler

import java.util.concurrent.ExecutionException
import java.util.concurrent.PriorityBlockingQueue
import java.util.concurrent.ThreadPoolExecutor
import java.util.concurrent.TimeUnit

internal object Workers {
    private const val STACK_SIZE = 64L * 1024 * 1024
    private const val IDLE_SECONDS = 30L
    private val count = Runtime.getRuntime().availableProcessors()
    private val executor = ThreadPoolExecutor(count, count, IDLE_SECONDS, TimeUnit.SECONDS, PriorityBlockingQueue()) { task ->
        Thread.ofPlatform().daemon().name("sora-worker").stackSize(STACK_SIZE).unstarted(task)
    }.apply { allowCoreThreadTimeOut(true) }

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
