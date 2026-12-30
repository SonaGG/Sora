@file:OptIn(ExperimentalAtomicApi::class)

package gg.sona.sora

import kotlin.concurrent.atomics.AtomicInt
import kotlin.concurrent.atomics.ExperimentalAtomicApi

internal class ReferenceCount {
    private val count = owning(AtomicInt(1))

    fun add() {
        if (addReference(count, 1) <= 0) refuse()
    }

    fun addIfHeld(): Boolean {
        while (true) {
            val current = count.load()
            if (current == 0) return false
            if (count.compareAndSet(current, current + 1)) return true
        }
    }

    fun remove(): Boolean {
        val previous = count.fetchAndAdd(-1)
        if (previous <= 0) refuse()
        return previous == 1
    }

    fun dispose() = reclaim(count)

    private fun refuse(): Nothing = throw IllegalStateException("This Arc was closed already")
}
