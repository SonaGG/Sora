@file:OptIn(ExperimentalAtomicApi::class)

package gg.sona.sora.concurrent

import gg.sona.sora.Permanent
import gg.sona.sora.awaitChange
import gg.sona.sora.wake
import kotlin.concurrent.atomics.AtomicInt
import kotlin.concurrent.atomics.ExperimentalAtomicApi
import kotlin.concurrent.atomics.decrementAndFetch
import kotlin.concurrent.atomics.incrementAndFetch

internal object TaskQueue {
    private const val SPINS = 2000
    private val lock = Lock()
    private val waiting = AtomicInt(0)
    private val idle = AtomicInt(0)
    private var first: Task? = null
    private var last: Task? = null
    private var started = 0

    fun add(task: Task) {
        val starts = lock.withLock {
            val previous = last
            task.previous = previous
            if (previous == null) first = task else previous.next = task
            last = task
            waiting.incrementAndFetch()
            if (idle.load() == 0 && started < JobPool.size) ++started else 0
        }
        if (starts > 0) startWorker(starts)
        wake(waiting)
    }

    fun takeOf(group: JobGroup): Task? = lock.withLock {
        var task = last
        while (task != null && task.group !== group) task = task.previous
        if (task != null) remove(task)
        task
    }

    @Permanent
    private fun startWorker(index: Int) = startThread("parallel $index", ::work)

    private fun work() {
        while (true) {
            var spins = 0
            while (waiting.load() == 0 && spins < SPINS) spins++
            val task = lock.withLock { first?.also(::remove) }
            if (task == null) rest() else task.run()
        }
    }

    private fun rest() {
        idle.incrementAndFetch()
        awaitChange(waiting, 0)
        idle.decrementAndFetch()
    }

    private fun remove(task: Task) {
        val previous = task.previous
        val next = task.next
        if (previous == null) first = next else previous.next = next
        if (next == null) last = previous else next.previous = previous
        waiting.decrementAndFetch()
    }
}
