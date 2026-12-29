@file:OptIn(ExperimentalForeignApi::class, ExperimentalNativeApi::class, NativeRuntimeApi::class)

package crowding

import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.toCPointer
import marking.Forest
import platform.windows.MEM_RESERVE
import platform.windows.PAGE_NOACCESS
import platform.windows.VirtualAlloc
import kotlin.experimental.ExperimentalNativeApi
import kotlin.native.ref.createCleaner
import kotlin.native.runtime.GC
import kotlin.native.runtime.NativeRuntimeApi

private const val BLOCK = 0x4000000L
private const val LIMIT = 0x800000000L

private class Resource(name: String) {
    private val cleaner = createCleaner(name) { println("cleaned $it") }
}

private fun useResource() = Resource("first").hashCode()

private fun reserveLowAddresses() = (BLOCK until LIMIT step BLOCK)
    .count { VirtualAlloc(it.toCPointer(), BLOCK.toULong(), MEM_RESERVE.toUInt(), PAGE_NOACCESS.toUInt()) != null }

fun main() {
    println(reserveLowAddresses() > 100)
    val forest = Forest(1000, 1)
    forest.change(20_000)
    println(forest.count())
    useResource()
    GC.collect()
    println("done")
}
