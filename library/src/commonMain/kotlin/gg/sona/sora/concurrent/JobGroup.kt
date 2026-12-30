@file:OptIn(ExperimentalAtomicApi::class)

package gg.sona.sora.concurrent

import gg.sona.sora.Permanent
import gg.sona.sora.awaitChange
import gg.sona.sora.hasCollector
import gg.sona.sora.owning
import gg.sona.sora.reclaim
import gg.sona.sora.wake
import kotlin.concurrent.atomics.AtomicInt
import kotlin.concurrent.atomics.AtomicReference
import kotlin.concurrent.atomics.ExperimentalAtomicApi
import kotlin.concurrent.atomics.decrementAndFetch
import kotlin.concurrent.atomics.incrementAndFetch

internal class JobGroup {
    private val pending = owning(AtomicInt(0))
    private val waiting = owning(AtomicReference<Parker?>(null))
    private val failures = owning(AtomicReference<Failure?>(null))

    fun start(action: () -> Unit, isReclaimed: Boolean = false) {
        if (JobPool.size == 0) {
            run(action)
            if (isReclaimed) reclaim(action)
            return
        }
        pending.incrementAndFetch()
        JobPool.add(owning(Task(this, action, isReclaimed)))
    }

    fun run(action: () -> Unit) {
        try {
            action()
        } catch (failure: Throwable) {
            add(failure)
        }
    }

    fun finish() {
        val word = pending
        if (word.decrementAndFetch() != 0) return
        if (hasCollector()) waiting.load()?.unpark() else wake(word)
    }

    fun join() {
        while (pending.load() != 0) JobPool.takeOf(this)?.run() ?: break
        if (pending.load() != 0) await()
        fail(failures.exchange(null) ?: return)
    }

    fun dispose() {
        reclaim(pending)
        reclaim(waiting)
        reclaim(failures)
    }

    private fun fail(first: Failure): Nothing {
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
        if (!hasCollector()) return awaitWord()
        val parker = Parkers.take()
        waiting.store(parker)
        while (pending.load() != 0) parker.park()
        waiting.store(null)
        Parkers.give(parker)
    }

    private fun awaitWord() {
        while (true) {
            val left = pending.load()
            if (left == 0) return
            awaitChange(pending, left)
        }
    }

    @Permanent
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
