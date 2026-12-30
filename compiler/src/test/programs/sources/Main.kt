@file:OptIn(kotlinx.cinterop.ExperimentalForeignApi::class)
package sources

import compiled.calls
import compiled.doubled

fun second(): Int = doubled(5)

fun main() {
    println(doubled(4))
    println(second())
    println(calls())
}
