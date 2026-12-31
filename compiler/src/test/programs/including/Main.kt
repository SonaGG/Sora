@file:OptIn(kotlinx.cinterop.ExperimentalForeignApi::class)
package including

import bundled.twice

fun main() = println(twice(21))
