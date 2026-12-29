package vectors

import kotlin.math.abs
import kotlin.math.sqrt

fun scale(target: FloatArray, source: FloatArray, factor: Float) {
    for (index in target.indices) target[index] = target[index] + source[index] * factor
}

fun divide(target: DoubleArray, source: DoubleArray) {
    for (index in target.indices) target[index] = sqrt(abs(target[index])) / source[index] - source[index]
}

fun blend(target: IntArray, source: IntArray) {
    for (index in target.indices) {
        val first = target[index]
        val second = source[index]
        val red = ((first shr 16 and 255) + (second shr 16 and 255)) shr 1
        val green = ((first shr 8 and 255) + (second shr 8 and 255)) shr 1
        val blue = ((first and 255) + (second and 255)) shr 1
        target[index] = red shl 16 or (green shl 8) or blue
    }
}

fun mix(target: LongArray, source: LongArray) {
    for (index in target.indices) target[index] = (target[index] xor source[index]) + (source[index] ushr 7) - index
}

fun convert(target: FloatArray, source: IntArray) {
    for (index in target.indices) target[index] = source[index] / 3f
}

fun total(values: IntArray): Int {
    var sum = 0
    for (value in values) sum += value * value
    return sum
}

fun range(values: IntArray): Int {
    var smallest = Int.MAX_VALUE
    var largest = Int.MIN_VALUE
    for (value in values) {
        smallest = minOf(smallest, value)
        largest = maxOf(largest, value)
    }
    return largest xor smallest
}

fun count(values: ByteArray, wanted: Byte): Int {
    var found = 0
    for (value in values) if (value == wanted) found++
    return found
}
