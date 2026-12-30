package erasure

private val numbers = IntArray(1000) { it - 3 }

private inline fun <T> pick(first: T, second: T, isFirst: (T) -> Boolean): T = if (isFirst(first)) first else second

private inline fun <T> last(initial: T, count: Int, next: (T, Int) -> T?): T {
    var result = initial
    for (index in 0..<count) result = next(result, index) ?: return result
    return result
}

private inline fun <T> latest(count: Int, next: (Int) -> T): T? {
    var result: T? = null
    for (index in 0..<count) result = next(index)
    return result
}

private inline fun <T> attempt(value: T, action: (T) -> T): T = try {
    action(value)
} catch (_: IllegalStateException) {
    value
}

private inline fun <T> mixed(value: T): Any? {
    var result: Any? = value
    repeat(3) { result = if (it == 1) "text" else value }
    return result
}

private fun find(limit: Int): String {
    val found = numbers.fold(0L) { sum, value -> if (sum > limit) return "stopped at $sum" else sum + value }
    return "summed $found"
}

fun main() {
    println(numbers.fold(0) { sum, value -> sum + value * value })
    println(numbers.fold(0.5) { sum, value -> sum + value })
    println(numbers.fold(true) { all, value -> all && value > -4 })
    println(numbers.fold('a') { letter, value -> if (value % 200 == 0) letter + 1 else letter })
    println(numbers.fold(Meters(1.5)) { sum, value -> Meters(sum.value + value) })
    println(numbers.fold(Direction(0f, 1f)) { sum, value -> Direction(sum.x + value, -sum.y) })
    println(numbers.fold(null as Int?) { most, value -> if (most == null || value > most) value else most })
    println(numbers.fold<Any>(0) { kept, value -> if (value == 500) "half" else kept })
    println(find(100) + ", " + find(Int.MAX_VALUE))
    println(pick(3, 4) { it > 3 } + pick(5, 6) { it > 3 })
    println(last(1, 40) { value, index -> if (index > 20) null else value * 2 })
    println(latest(5) { it * 1000 })
    println(latest(0) { it * 1000 })
    println(attempt(7) { if (it > 5) error("large") else it + 1 } + attempt(3) { if (it > 5) error("large") else it + 1 })
    println(mixed(12))
    println(1000.let { value -> { value + 1 } }())
    println(listOf(5, 1, 9).maxOf { it * 2L } + listOf(2.5f, 1f).minOf { it })
    println(200.also { println(it) }.run { this / 3 })
    println(numbers.runningFold(0) { sum, value -> sum + value }.last())
}
