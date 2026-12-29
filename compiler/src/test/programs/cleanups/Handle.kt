@file:OptIn(ExperimentalNativeApi::class, ExperimentalForeignApi::class, ExperimentalAtomicApi::class)

package cleanups

import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.StableRef
import kotlin.concurrent.atomics.ExperimentalAtomicApi
import kotlin.concurrent.atomics.plusAssign
import kotlin.experimental.ExperimentalNativeApi
import kotlin.native.ref.createCleaner

class Handle(val number: Int) {
    val name = this::class.simpleName
    private val reference = StableRef.create(listOf(number, name))
    private val cleaner = createCleaner(reference) {
        total += it.get().first() as Int
        it.dispose()
    }

    fun describe() = reference.get().joinToString(" ")
}
