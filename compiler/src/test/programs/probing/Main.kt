package probing

private val sizes = listOf(0, 1, 2, 64, 65, 66, 67, 130, 131, 132, 257, 258, 321, 322, 323, 700, 2000)

private fun raise(values: IntArray, start: Int, end: Int, least: Int) {
    for (index in start..<end) {
        val old = values[index]
        val new = if (old < least) least else old
        if (new != old) values[index] = new
    }
}

private fun follow(values: IntArray) {
    for (index in 1..<values.size) {
        val new = minOf(values[index], values[index - 1])
        if (values[index] != new) values[index] = new
    }
}

private fun grow(values: IntArray, amounts: IntArray) {
    for (index in values.indices) {
        val old = values[index]
        val new = old + amounts[index]
        if (new != old) values[index] = new
    }
}

private fun fails(block: () -> Unit): Boolean = try {
    block()
    false
} catch (_: IndexOutOfBoundsException) {
    true
}

private fun single(size: Int, change: Int) {
    val values = IntArray(size) { 10 + it }
    if (change < size) values[change] = -4
    raise(values, 0, size, 5)
    check(values.withIndex().all { (index, value) -> value == if (index == change) 5 else 10 + index })
}

fun main() {
    for (size in sizes) {
        for (change in 0..size) single(size, change)
        val dense = IntArray(size) { it * 31 % 17 - 8 }
        raise(dense, 0, size, 0)
        val steps = IntArray(size) { if (it == size / 2) 3 else 1000 - it / 100 }
        follow(steps)
        val sparse = IntArray(size) { Int.MAX_VALUE - it % 3 }
        grow(sparse, IntArray(size) { if (it % 70 == 69) it else 0 })
        println(listOf(size, dense.contentHashCode(), steps.contentHashCode(), sparse.contentHashCode()))
        val links = Links(size, size / 8)
        println(listOf(links.move(0, size, 40), links.move(0, size, 40), links.move(size / 3, size, 12), links.jump(size / 2, 20)))
        val outside = IntArray(size) { -it }
        println(listOf(fails { raise(outside, 0, size + 1, -90) }, fails { raise(outside, -1, size, -80) }, outside.contentHashCode()))
        println(listOf(fails { links.move(0, size + 1, 5) }, fails { links.move(Int.MAX_VALUE - 70, Int.MAX_VALUE, 5) }, links.fields.contentHashCode()))
    }
}
