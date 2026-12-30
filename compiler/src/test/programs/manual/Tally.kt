@file:OptIn(ExperimentalAtomicApi::class)

package manual

import kotlin.concurrent.atomics.AtomicInt
import kotlin.concurrent.atomics.AtomicLong
import kotlin.concurrent.atomics.ExperimentalAtomicApi

object Tally {
    private val calls = AtomicInt(0)
    private val total = AtomicLong(0)

    val count: Int get() = calls.load()
    val sum: Long get() = total.load()

    fun add(id: Int) {
        calls.fetchAndAdd(1)
        total.fetchAndAdd(id.toLong())
    }
}
