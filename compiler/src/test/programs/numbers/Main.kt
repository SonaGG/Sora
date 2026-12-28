package numbers

private fun fibonacci(n: Int): Int = if (n < 2) n else fibonacci(n - 1) + fibonacci(n - 2)

private fun collatz(start: Long): Int {
    var value = start
    var steps = 0
    while (value != 1L) {
        value = if (value % 2 == 0L) value / 2 else value * 3 + 1
        steps++
    }
    return steps
}

private fun firstMultiple(of: Int, above: Int): Int {
    var candidate = above
    while (true) {
        candidate++
        if (candidate % of != 0) continue
        break
    }
    return candidate
}

private fun describe(value: Int): String = when {
    value < 0 -> "negative"
    value == 0 -> "zero"
    value > 100 && value % 2 == 0 -> "large even"
    else -> "other"
}

private fun digits(value: Int): Int {
    var rest = value
    var count = 0
    do {
        val next = rest / 10
        rest = next
        count++
    } while (next != 0)
    return count
}

fun main() {
    println(fibonacci(30))
    println(collatz(27))
    println(firstMultiple(7, 50))
    println(describe(-5))
    println(describe(0))
    println(describe(102))
    println(describe(7))
    println(digits(90210))
    println(Int.MIN_VALUE)
    println(Long.MIN_VALUE)
    val minimum = Int.MIN_VALUE
    val minusOne = -fibonacci(1)
    println(minimum / minusOne)
    println(minimum % minusOne)
    println(-7 / 2)
    println(-7 % 2)
    println(1 shl 33)
    println(-1 ushr 28)
    println(-16 shr 2)
    println(1L shl 40)
    println(300.toByte())
    println('x')
    println(true)
    println("sum: ${2 + 3}, long: ${4_000_000_000L}, flag: ${1 > 2}")
}
