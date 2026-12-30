@file:OptIn(ExperimentalAtomicApi::class)

package gg.sona.sora.concurrent

import gg.sona.sora.hasCollector
import kotlin.concurrent.atomics.AtomicInt
import kotlin.concurrent.atomics.ExperimentalAtomicApi

internal object JobPool {
    private const val SPINS = 2000
    val size = maxOf(processorCount() - 1, 0)
    private val lock = Lock()
    private val tasks = ArrayDeque<Task>()
    private val idle = ArrayList<Parker>(size)
    private val waiting = AtomicInt(0)
    private var started = 0

    fun add(task: Task) {
        if (!hasCollector()) return TaskQueue.add(task)
        var starts = 0
        val parker = lock.withLock {
            tasks.addLast(task)
            waiting.store(tasks.size)
            idle.removeLastOrNull().also { if (it == null && started < size) starts = ++started }
        }
        if (parker != null) parker.unpark() else if (starts > 0) startThread("parallel $starts", ::work)
    }

    fun takeOf(group: JobGroup): Task? = if (!hasCollector()) TaskQueue.takeOf(group) else lock.withLock {
        val index = tasks.indexOfLast { it.group === group }
        if (index < 0) null else tasks.removeAt(index).also { waiting.store(tasks.size) }
    }

    private fun work() {
        val parker = createParker()
        while (true) {
            var spins = 0
            while (waiting.load() == 0 && spins < SPINS) spins++
            val task = take(parker)
            if (task == null) parker.park() else task.run()
        }
    }

    private fun take(parker: Parker): Task? = lock.withLock {
        val task = tasks.removeFirstOrNull()
        if (task == null) idle.add(parker) else waiting.store(tasks.size)
        task
    }
}
