package jumps

private val places = listOf(-3, 0, 1, 2, 7, 15, 16, 40, Int.MAX_VALUE, Int.MIN_VALUE)
private val gaps = listOf(0, 1, 5, 14, 100, Int.MAX_VALUE)

private fun visit(values: IntArray, start: Int, place: Int, gap: Int): Int {
    var index = start
    var hash = 17
    while (index < values.size) {
        hash = hash * 31 + values[index]
        values[index] += index
        index++
        if (index == place) index += gap
    }
    return hash * 31 + index
}

private fun repeatOnce(start: Int, limit: Int, place: Int, gap: Int): Long {
    var index = start
    var steps = 0
    var sum = 0L
    do {
        sum = sum * 7 + index
        index++
        if (index == place) index += gap
    } while (index < limit && ++steps < 50)
    return sum * 100 + steps
}

private fun back(limit: Int, place: Int, gap: Int): Long {
    var index = 0
    var steps = 0
    var sum = 0L
    while (index < limit) {
        sum = sum * 3 + index
        index++
        if (index == place) index -= gap
        if (++steps == 90) return -sum
    }
    return sum
}

private fun wrap(start: Int, place: Int, gap: Int): Long {
    var index = start
    var sum = 0L
    while (index < Int.MAX_VALUE) {
        sum += index
        index++
        if (index == place) index += gap
        if (sum > 40_000_000_000L || sum < -9_000_000_000L) return -sum
    }
    return sum
}

private fun fill(values: Array<String?>, place: Int, gap: Int): Int {
    var index = 0
    var filled = 0
    while (index < values.size) {
        values[index] = "at $index"
        filled++
        index++
        if (index == place) index += gap
    }
    return filled
}

private fun outside(values: IntArray, limit: Int, place: Int, gap: Int): Int {
    var index = 0
    var sum = 0
    while (index < limit) {
        sum += values[index]
        index++
        if (index == place) index += gap
    }
    return sum
}

private fun attempt(block: () -> Int): Int? = try {
    block()
} catch (_: IndexOutOfBoundsException) {
    null
}

fun main() {
    for (place in places) {
        println(gaps.map { attempt { visit(IntArray(16) { value -> value * value }, 0, place, it) } })
        println(gaps.map { attempt { visit(IntArray(16) { value -> value - 3 }, 5, place, it) } })
        println(gaps.map { attempt { visit(IntArray(16), 16, place, it) } })
        println(gaps.map { repeatOnce(3, 12, place, it) } + repeatOnce(20, 12, place, 2) + repeatOnce(Int.MAX_VALUE, 12, place, 3))
        println(listOf(1, 2, 6).map { back(20, place, it) })
        println(listOf(Int.MAX_VALUE - 9, Int.MAX_VALUE - 1).map { wrap(it, place, 4) })
    }
    println(wrap(Int.MAX_VALUE - 9, Int.MAX_VALUE - 4, 20))
    val names = arrayOfNulls<String>(5_000)
    println("${fill(names, 1_200, 3_000)} ${names[1_199]} ${names[1_200]} ${names[4_200]} ${names.count { it == null }}")
    println(outside(IntArray(8) { it }, 30, 4, 26))
    println(attempt { outside(IntArray(8) { it }, 30, 4, 25) })
    println(attempt { outside(IntArray(8) { it }, 30, 4, -5) })
}
