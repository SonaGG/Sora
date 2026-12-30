@file:OptIn(ExperimentalAtomicApi::class)

package gg.sona.sora.concurrent

import kotlin.concurrent.atomics.AtomicInt
import kotlin.concurrent.atomics.AtomicReference
import kotlin.concurrent.atomics.ExperimentalAtomicApi

internal class Lock {
    private val state = AtomicInt(FREE)
    private val waiters = AtomicReference<Waiter?>(null)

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
        val parker = Parkers.take()
        while (true) {
            add(parker)
            if (state.exchange(CONTENDED) == FREE) break
            parker.park()
        }
        Parkers.give(parker)
    }

    private fun add(parker: Parker) {
        while (true) {
            val first = waiters.load()
            if (waiters.compareAndSet(first, Waiter(parker, first))) return
        }
    }

    private fun wake() {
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
