@file:OptIn(ExperimentalAtomicApi::class)

package gg.sona.sora.concurrent

import kotlin.concurrent.atomics.AtomicInt
import kotlin.concurrent.atomics.AtomicReference
import kotlin.concurrent.atomics.ExperimentalAtomicApi
import kotlin.concurrent.atomics.decrementAndFetch
import kotlin.concurrent.atomics.incrementAndFetch

internal class JobGroup {
    private val pending = AtomicInt(0)
    private val waiting = AtomicReference<Parker?>(null)
    private val failures = AtomicReference<Failure?>(null)

    fun start(action: () -> Unit) {
        if (JobPool.size == 0) return run(action)
        pending.incrementAndFetch()
        JobPool.add(Task(this, action))
    }

    fun run(action: () -> Unit) {
        try {
            action()
        } catch (failure: Throwable) {
            add(failure)
        }
    }

    fun finish() {
        if (pending.decrementAndFetch() == 0) waiting.load()?.unpark()
    }

    fun join() {
        while (pending.load() != 0) JobPool.takeOf(this)?.run() ?: break
        if (pending.load() != 0) await()
        val first = failures.exchange(null) ?: return
        var last: Failure = first
        while (true) last = last.next ?: break
        var other: Failure? = first
        while (other != null && other !== last) {
            if (other.exception !== last.exception) last.exception.addSuppressed(other.exception)
            other = other.next
        }
        throw last.exception
    }

    private fun await() {
        repeat(SPINS) { if (pending.load() == 0) return }
        val parker = Parkers.take()
        waiting.store(parker)
        while (pending.load() != 0) parker.park()
        waiting.store(null)
        Parkers.give(parker)
    }

    private fun add(failure: Throwable) {
        while (true) {
            val first = failures.load()
            if (failures.compareAndSet(first, Failure(failure, first))) return
        }
    }

    private companion object {
        const val SPINS = 2000
    }
}
