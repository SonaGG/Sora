@file:OptIn(ExperimentalAtomicApi::class)

package gg.sona.sora.concurrent

import gg.sona.sora.awaitChange
import gg.sona.sora.hasCollector
import gg.sona.sora.owning
import gg.sona.sora.reclaim
import gg.sona.sora.wake
import kotlin.concurrent.atomics.AtomicInt
import kotlin.concurrent.atomics.AtomicReference
import kotlin.concurrent.atomics.ExperimentalAtomicApi

internal class Lock {
    private val state = owning(AtomicInt(FREE))
    private val waiters = owning(AtomicReference<Waiter?>(null))

    fun acquire() {
        if (!state.compareAndSet(FREE, HELD)) await()
    }

    fun release() {
        if (state.exchange(FREE) == CONTENDED) wake()
    }

    inline fun <R> withLock(action: () -> R): R {
        acquire()
        try {
            return action()
        } finally {
            release()
        }
    }

    private fun await() {
        repeat(SPINS) { if (state.load() == FREE && state.compareAndSet(FREE, HELD)) return }
        if (!hasCollector()) return awaitWord()
        val parker = Parkers.take()
        while (true) {
            add(parker)
            if (state.exchange(CONTENDED) == FREE) break
            parker.park()
        }
        Parkers.give(parker)
    }

    private fun awaitWord() {
        while (state.exchange(CONTENDED) != FREE) awaitChange(state, CONTENDED)
    }

    fun dispose() {
        reclaim(state)
        reclaim(waiters)
    }

    private fun add(parker: Parker) {
        while (true) {
            val first = waiters.load()
            if (waiters.compareAndSet(first, Waiter(parker, first))) return
        }
    }

    private fun wake() {
        if (!hasCollector()) return wake(state)
        var waiter = waiters.exchange(null)
        while (waiter != null) {
            waiter.parker.unpark()
            waiter = waiter.next
        }
    }

    private companion object {
        const val FREE = 0
        const val HELD = 1
        const val CONTENDED = 2
        const val SPINS = 100
    }
}
