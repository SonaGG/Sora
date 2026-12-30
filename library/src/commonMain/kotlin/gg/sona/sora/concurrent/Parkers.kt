@file:OptIn(ExperimentalAtomicApi::class)

package gg.sona.sora.concurrent

import kotlin.concurrent.atomics.AtomicReference
import kotlin.concurrent.atomics.ExperimentalAtomicApi

internal object Parkers {
    private val free = AtomicReference<Waiter?>(null)

    fun take(): Parker {
        while (true) {
            val first = free.load() ?: return createParker()
            if (free.compareAndSet(first, first.next)) return first.parker
        }
    }

    fun give(parker: Parker) {
        while (true) {
            val first = free.load()
            if (free.compareAndSet(first, Waiter(parker, first))) return
        }
    }
}
