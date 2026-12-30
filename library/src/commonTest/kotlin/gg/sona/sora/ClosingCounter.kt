@file:OptIn(ExperimentalAtomicApi::class)

package gg.sona.sora

import kotlin.concurrent.atomics.AtomicInt
import kotlin.concurrent.atomics.ExperimentalAtomicApi
import kotlin.concurrent.atomics.incrementAndFetch

@Owned
class ClosingCounter(private val closed: AtomicInt) : AutoCloseable {
    override fun close() {
        closed.incrementAndFetch()
    }
}
