package tuples

import gg.sona.sora.*

fun total(@Borrowed values: Slice<Vector>): Float {
    var sum = 0f
    values.forEach { sum += it.x }
    return sum
}

fun scale(@Exclusive values: Slice<Vector>, factor: Float) {
    for (index in values.indices) values[index] = values[index] * factor
}

fun <T> visit(@Borrowed values: NativeBuffer<T>, @Borrowed action: (Slice<T>) -> Unit) = action(values.slice(1, values.size))

fun buffers() {
    val vectors = NativeBuffer(6) { Vector(it.toFloat()) }
    vectors[2] = vectors[1] + vectors[3] * 2f
    vectors.update(4) { it * 0.5f }
    println(vectors.toList())
    println(total(vectors.slice()))
    println(total(vectors.slice(1, 3)))
    scale(vectors.exclusiveSlice(4), 10f)
    println(vectors.slice(3).slice(1, 3).toList())
    visit(vectors) { println("${it.size} ${it[0]}") }
    println(failure { vectors[6] })
    println(failure { vectors[-1] = vectors[0] })
    println(failure { vectors.slice(2, 7).toList() })
    println(failure { println(vectors.slice(2, 4)[2]) })
    vectors.close()
    NativeBuffer(3) { it % 2 == 0 }.use { println(it.toList()) }
    NativeBuffer(3) { 'a' + it }.use { println(it.toList()) }
    NativeBuffer(3) { (it - 1).toByte() }.use { println(it.toList()) }
    NativeBuffer(3) { Fraction(it, it + 1) }.use { println(it.toList()) }
    NativeBuffer(3) { it.toULong() - 1u }.use { println(it.toList()) }
    NativeBuffer(0) { it }.use { println(it.toList()) }
    println(failure { NativeBuffer(3) { index -> index.also { check(it < 2) } }.close() })
    NativeBuffer(100_000) { 0L }.use { buffer ->
        buffer.parallelFill { it * 2L }
        buffer.parallelSlices(grain = 1000) { start, slice -> for (index in slice.indices) slice[index] = slice[index] + start + index }
        println(buffer.indices.all { buffer[it] == it * 3L })
        buffer.fill(1)
        println(buffer.toList().sum())
    }
}
