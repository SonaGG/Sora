@file:OptIn(kotlin.native.runtime.NativeRuntimeApi::class)
package vacant

import kotlin.native.runtime.GC

fun main() {
    println(Vacant.entries)
    GC.collect()
    println(Vacant.entries.size)
}
