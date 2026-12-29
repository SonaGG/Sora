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

fun multiply(a: FloatArray, b: FloatArray, out: FloatArray) {
    for (column in 0 until 4) for (row in 0 until 4) {
        out[column * 4 + row] = a[row] * b[column * 4] + a[4 + row] * b[column * 4 + 1] + a[8 + row] * b[column * 4 + 2] + a[12 + row] * b[column * 4 + 3]
    }
}

fun rotate(matrix: IntArray, points: IntArray, at: Int) {
    val x = points[at]
    val y = points[at + 1]
    val z = points[at + 2]
    points[at] = matrix[0] * x + matrix[3] * y + matrix[6] * z
    points[at + 1] = matrix[1] * x + matrix[4] * y + matrix[7] * z
    points[at + 2] = matrix[2] * x + matrix[5] * y + matrix[8] * z
}

fun swap(values: LongArray, at: Long) {
    val first = values[(at - 2).toInt()]
    values[(at - 2).toInt()] = values[(at + 1).toInt()]
    values[(at + 1).toInt()] = values[(at - 1).toInt()]
    values[(at - 1).toInt()] = first
}

fun countDown(values: IntArray, at: Int) {
    values[at] = 30
    values[at - 1] = 20
    values[at - 2] = 10
}

fun mixed() {
    for (at in listOf(3, 2, 1, 0, 4, Int.MIN_VALUE)) {
        val values = IntArray(4)
        println("$at ${fails { countDown(values, at) }} ${values.joinToString()}")
    }
    for (sizes in listOf(listOf(16, 16, 16), listOf(16, 16, 11), listOf(13, 16, 16), listOf(16, 9, 16), listOf(0, 0, 0))) {
        val arrays = sizes.map { size -> FloatArray(size) { it + 1f } }
        println("${fails { multiply(arrays[0], arrays[1], arrays[2]) }} ${arrays[2].joinToString()}")
    }
    for (size in listOf(9, 8, 7, 3, 0)) for (at in listOf(0, 3, 4, -1, Int.MAX_VALUE)) {
        val points = IntArray(6) { it + 1 }
        println("$size $at ${fails { rotate(IntArray(size) { it }, points, at) }} ${points.joinToString()}")
    }
    for (at in listOf(2L, 3L, 4L, 1L, 0L, Long.MIN_VALUE)) {
        val values = LongArray(5) { it + 1L }
        println("$at ${fails { swap(values, at) }} ${values.joinToString()}")
    }
}

fun main() {
    direct()
    merged()
    mixed()
}
