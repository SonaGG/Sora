package deferral

fun trace(value: Int): Int = value.also { print("$it ") }

infix fun String.until(other: String): IntRange = length..other.length

fun checkRanges() {
    println(trace(2) in trace(1)..trace(3))
    println(trace(3) in trace(1) until trace(3))
    println(trace(3) !in trace(1)..<trace(3))
    println(Int.MIN_VALUE in 0 until Int.MIN_VALUE)
    println(Int.MAX_VALUE in 0..Int.MAX_VALUE)
    println(5L in 5L..5L)
    println(Long.MIN_VALUE in Long.MIN_VALUE until Long.MIN_VALUE)
    println('\uFFFF' in 'a'..'\uFFFF')
    println('b' in 'c'..'a')
    println(2 in ("a" until "abc"))
    println(-1 in 0u.toInt()..3)
}
