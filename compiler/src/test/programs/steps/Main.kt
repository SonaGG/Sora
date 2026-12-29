package steps

val edges = listOf(Int.MIN_VALUE, Int.MIN_VALUE + 1, -7, -1, 0, 1, 2, 10, Int.MAX_VALUE - 1, Int.MAX_VALUE)
val sizes = listOf(Int.MIN_VALUE + 1, -1_000_000_007, -8, -3, -1, 1, 3, 8, 1_000_000_007, Int.MAX_VALUE)

fun describe(action: () -> Any): String = try {
    action().toString()
} catch (exception: IllegalArgumentException) {
    exception.message.toString()
}

fun byThree(from: Int, to: Int): Int {
    var sum = 0
    for (index in from until to step 3) sum = sum * 31 + index
    return sum
}

fun byFourDown(from: Long, to: Long): Long {
    var sum = 0L
    for (index in from downTo to step 4) sum = sum * 31 + index
    return sum
}

fun main() {
    for (step in sizes) println(edges.map { start -> edges.map { end -> IntProgression.fromClosedRange(start, end, step).last } })
    val wide = edges.map { it.toLong() } + Long.MIN_VALUE + Long.MAX_VALUE
    for (step in sizes.map { it.toLong() } + Long.MAX_VALUE + (Long.MIN_VALUE + 1)) {
        println(wide.map { start -> wide.map { end -> LongProgression.fromClosedRange(start, end, step).last } })
    }
    println(listOf(5u, UInt.MAX_VALUE, 0u).map { UIntProgression.fromClosedRange(1u, it, 7).last })
    println("${byThree(-4, 30)} ${byThree(5, 5)} ${byFourDown(9, -30)} ${byFourDown(-1, 0)}")
    println(describe { IntProgression.fromClosedRange(1, 5, 0) })
    println(describe { LongProgression.fromClosedRange(1, 5, Long.MIN_VALUE) })
    println(describe { 1..5 step 0 })
}
