@file:OptIn(ExperimentalNativeApi::class)
package bytes

import kotlin.experimental.ExperimentalNativeApi

fun fails(action: () -> Unit): Boolean = try {
    action()
    false
} catch (_: IndexOutOfBoundsException) {
    true
}

fun put(target: ByteArray, at: Int, value: Int): Int {
    target[at] = value.toByte()
    target[at + 1] = (value ushr 8).toByte()
    target[at + 2] = (value ushr 16).toByte()
    target[at + 3] = (value ushr 24).toByte()
    return at + 4
}

fun get(source: ByteArray, at: Int): Int =
    (source[at].toInt() and 255) or ((source[at + 1].toInt() and 255) shl 8) or
        ((source[at + 2].toInt() and 255) shl 16) or ((source[at + 3].toInt() and 255) shl 24)

fun putAll(target: ByteArray, start: Int, source: FloatArray, count: Int): Int {
    var at = start
    for (index in 0 until count) at = put(target, at, source[index].toRawBits())
    return at
}

fun sum(source: ByteArray, count: Int): Int {
    var result = 0
    for (index in 0 until count) result += get(source, index * 4)
    return result
}

fun direct() {
    val bytes = ByteArray(9)
    bytes.setIntAt(1, 0x01020304)
    bytes.setShortAt(5, -2)
    bytes.setCharAt(7, 'k')
    println(bytes.joinToString())
    println("${bytes.getIntAt(1)} ${bytes.getShortAt(5)} ${bytes.getCharAt(7)} ${bytes.getLongAt(1)}")
    bytes.setLongAt(0, Long.MIN_VALUE + 5)
    println("${bytes.getLongAt(0)} ${bytes.getUIntAt(4)}")
    bytes.setFloatAt(3, 1.5f)
    println(bytes.getFloatAt(3))
    bytes.setDoubleAt(1, -2.25)
    println(bytes.getDoubleAt(1))
    println(listOf(-1, 5, 6, 9, Int.MAX_VALUE, Int.MIN_VALUE).map { fails { bytes.setIntAt(it, 7) } })
    println(listOf(-1, 1, 2, Int.MAX_VALUE).map { fails { bytes.getLongAt(it) } })
    println(fails { ByteArray(2).getIntAt(0) })
    println(bytes.joinToString())
}

fun merged() {
    val floats = FloatArray(5) { it - 1.5f }
    val bytes = ByteArray(22)
    println(putAll(bytes, 1, floats, 5))
    println(bytes.joinToString())
    println(sum(bytes, 5))
    for (start in listOf(3, 4, 5, -1, Int.MAX_VALUE - 1)) {
        val target = ByteArray(22)
        println("$start ${fails { putAll(target, start, floats, 5) }} ${target.joinToString()}")
    }
    println(fails { sum(bytes, 6) })
}

fun main() {
    direct()
    merged()
}
