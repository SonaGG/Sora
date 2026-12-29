@file:Suppress("DEPRECATION_ERROR", "DEPRECATION")
@file:OptIn(kotlinx.cinterop.ExperimentalForeignApi::class, ExperimentalUnsignedTypes::class, kotlin.native.runtime.NativeRuntimeApi::class)
package blobs

import kotlinx.cinterop.*
val b = immutableBlobOf(0, 1, 127, 128, 255, 77)
fun main() {
    println(b.size); println(b[3]); for (x in b) print("$x "); println()
    println(b.toByteArray().toList()); println(b.toByteArray(1, 3).toList()); println(b.toUByteArray(2).toList())
    val p = b.asCPointer(1); println(p[0]); println(p[3]); println(b.asUCPointer()[4])
    try { println(b[6]) } catch (e: Throwable) { println(e) }
    try { println(b.toByteArray(3, 9)) } catch (e: Throwable) { println(e) }
    try { println(b.toByteArray(-1, 2)) } catch (e: Throwable) { println(e) }
    println(kotlin.native.runtime.Debugging.dumpMemory(-1L))
}
