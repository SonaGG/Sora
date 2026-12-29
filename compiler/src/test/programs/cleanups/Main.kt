@file:OptIn(NativeRuntimeApi::class, ExperimentalAtomicApi::class)

package cleanups

import kotlin.concurrent.atomics.AtomicInt
import kotlin.concurrent.atomics.ExperimentalAtomicApi
import kotlin.native.runtime.GC
import kotlin.native.runtime.NativeRuntimeApi

val total = AtomicInt(0)

private const val COUNT = 4000
private const val KEPT = 500

private fun use(): List<String> {
    val kept = ArrayList<Handle>()
    for (number in 1..COUNT) {
        val handle = Handle(number)
        if (number % (COUNT / KEPT) == 0) kept.add(handle)
    }
    GC.collect()
    return listOf(kept.first().describe(), kept.last().describe(), "${kept.sumOf { it.number }}", "${kept.map { it.name }.toSet()}")
}

fun main() {
    use().forEach(::println)
    GC.collect()
    println(total.load())
    println(listOf(total::class.simpleName, Handle::class.simpleName, Handle::class.qualifiedName))
}
