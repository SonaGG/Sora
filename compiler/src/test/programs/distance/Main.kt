@file:OptIn(kotlinx.cinterop.ExperimentalForeignApi::class)
package distance

import distant.distant

fun check(value: Int): Int = if (distant(value) == 0) throw IllegalArgumentException("$value") else distant(value)

fun main() {
    println(check(13))
    try {
        check(-1)
    } catch (failure: IllegalArgumentException) {
        println(failure.message)
    }
}
