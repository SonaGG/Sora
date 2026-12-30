@file:OptIn(ExperimentalNativeApi::class, ExperimentalAtomicApi::class)

package holding

import kotlin.concurrent.atomics.AtomicInt
import kotlin.concurrent.atomics.ExperimentalAtomicApi
import kotlin.experimental.ExperimentalNativeApi
import kotlin.native.ref.createCleaner

val released = AtomicInt(0)

abstract class Handle(val address: Long) {
    private val cleaner = createCleaner(address) { released.fetchAndAdd(1 shl it.toInt()) }
}
