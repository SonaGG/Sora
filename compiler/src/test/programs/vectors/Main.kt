package vectors

private val SPECIAL = floatArrayOf(
    0f, -0f, Float.NaN, Float.POSITIVE_INFINITY, Float.NEGATIVE_INFINITY, Float.MIN_VALUE, -Float.MIN_VALUE, Float.MAX_VALUE, 1e-40f, 1.0000001f,
)

private fun number(index: Int): Int = index * 1_103_515_245 + 12_345

private fun float(index: Int): Float = if (index % 7 == 3) SPECIAL[index % SPECIAL.size] else number(index) / 65_537f

private fun double(index: Int): Double = if (index % 11 == 5) SPECIAL[index % SPECIAL.size].toDouble() else number(index) / 257.0

private fun digest(bits: List<Long>): Long = bits.fold(17L) { hash, value -> hash * 1_000_003 + value }

private fun results(size: Int): List<Long> {
    val floats = FloatArray(size, ::float)
    val doubles = DoubleArray(size, ::double)
    val integers = IntArray(size, ::number)
    val longs = LongArray(size) { number(it).toLong() * number(it + 1) }
    scale(floats, FloatArray(size) { float(it + 1) }, 0.1f)
    divide(doubles, DoubleArray(size) { double(it + 1) })
    mix(longs, LongArray(size) { number(it).toLong() shl 13 })
    val sums = listOf(total(integers), range(integers), count(ByteArray(size) { number(it).toByte() }, 5)).map(Int::toLong)
    val converted = FloatArray(size).also { convert(it, integers) }
    blend(integers, IntArray(size) { number(it + 3) })
    return listOf(
        digest(floats.map { it.toRawBits().toLong() }),
        digest(doubles.map(Double::toRawBits)),
        digest(longs.asList()),
        digest(converted.map { it.toRawBits().toLong() }),
        digest(integers.map(Int::toLong)),
    ) + sums
}

fun main() {
    for (size in listOf(0, 1, 7, 95, 96, 97, 128, 200, 255, 1000, 4097, 9001)) println("$size ${results(size)} ${merged(size)}")
}
