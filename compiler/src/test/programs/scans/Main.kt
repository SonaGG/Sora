package scans

private val sizes = listOf(0, 1, 2, 3, 4, 5, 7, 64, 9_001)

private fun crossed(limit: Int): Long {
    val composite = BooleanArray(limit + 1)
    var sum = 0L
    for (candidate in 2..limit) {
        if (composite[candidate]) continue
        sum += candidate
        var multiple = candidate.toLong() * candidate
        while (multiple <= limit) {
            composite[multiple.toInt()] = true
            multiple += candidate
        }
    }
    return sum
}

private fun described(values: IntArray, wanted: Int): String {
    var text = ""
    var found = 0
    for (index in values.indices) {
        if (values[index] != wanted) continue
        text = (text + index).takeLast(12)
        found++
    }
    return "$text/$found"
}

private fun backwards(values: IntArray, wanted: Int): Int {
    var hash = 1
    for (index in values.indices.reversed()) {
        if (values[index] == wanted) continue
        for (step in 0..<values[index]) hash = hash * 31 + step + index
    }
    return hash
}

private fun until(values: IntArray, wanted: Int, most: Int): Int {
    var last = -1
    var found = 0
    var index = 0
    while (index < values.size) {
        if (values[index] == wanted) {
            last = index + described(values, last).length
            if (++found == most) return last * 100 + found
        }
        index++
    }
    return last
}

private fun counted(values: IntArray, wanted: Int): List<Int> {
    val places = ArrayList<Int>()
    var skipped = 0
    for ((index, value) in values.withIndex()) {
        if (value != wanted) {
            skipped++
            continue
        }
        places.add(index - skipped)
        skipped = 0
    }
    places.add(skipped)
    return places
}

private fun stepped(from: Long, limit: Long, step: Long): Long {
    var place = from
    var sum = 0L
    while (place < limit) {
        sum = sum * 3 + place
        place += step
    }
    return sum xor place
}

private fun narrow(from: Int, limit: Int, step: Int): Int {
    var place = from
    var sum = 0
    while (place > limit) {
        sum = sum * 3 + place
        place -= step
    }
    return sum xor place
}

fun main() {
    for (size in sizes) {
        val values = IntArray(size) { it * 7 % 5 }
        println("$size ${crossed(size)} ${described(values, 3)} ${backwards(values, 2)} ${counted(values, 4).hashCode()}")
        println("${described(values, 9)} ${backwards(IntArray(size), 0)} ${until(values, 1, 3)} ${until(values, 9, 1)}")
    }
    for (step in listOf(1L, 2, 3, 1_000, 123_456_789)) {
        println(listOf(0L, 1, 4_095, 4_096, 4_097, 12_289).joinToString { stepped(-5, it * step, step).toString() })
        println(stepped(Long.MAX_VALUE - 9_000 * step, Long.MAX_VALUE - step, step))
    }
    for (step in listOf(1, 2, 5, 60_000)) {
        println(listOf(0, 1, 4_095, 4_096, 4_097, 12_289).joinToString { narrow(5, -it * step, step).toString() })
        println(narrow(Int.MIN_VALUE + 9_000 * step, Int.MIN_VALUE + step, step))
    }
}
