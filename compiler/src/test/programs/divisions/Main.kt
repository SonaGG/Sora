package divisions

private val DIVIDENDS = intArrayOf(Int.MIN_VALUE, Int.MIN_VALUE + 1, -64, -7, -1, 0, 1, 7, 64, Int.MAX_VALUE)
private val DIVISORS = intArrayOf(Int.MIN_VALUE, -64, -3, -2, -1, 1, 2, 3, 64, Int.MAX_VALUE)

private fun quotients(divisor: Int): Int {
    var hash = 0
    for (value in DIVIDENDS) hash = hash * 31 + value / divisor
    return hash
}

private fun remainders(divisor: Int): Int {
    var hash = 0
    for (value in DIVIDENDS) hash = hash * 31 + value % divisor
    return hash
}

private fun both(divisor: Int): Int {
    var hash = 0
    for (value in DIVIDENDS) hash = hash * 31 + (value / divisor xor value % divisor)
    return hash
}

private fun columns(size: Int, count: Int): Int {
    var hash = 0
    for (index in 0..<count) hash = hash * 31 + ((index * 64 / size and 63) shl 6 or 5)
    return hash
}

private fun halves(divisor: Int): Int {
    var hash = 0
    for (value in DIVIDENDS) hash = hash * 31 + (value / divisor shr 1) + (value / divisor).toByte()
    return hash
}

private fun scaled(divisor: Int): Int {
    var hash = 0
    for (value in DIVIDENDS) hash = hash * 31 + (value * 4) / divisor * 3 - 1
    return hash
}

private fun wide(divisor: Long): Long {
    var hash = 0L
    for (value in DIVIDENDS) hash = hash * 31 + (value - Long.MAX_VALUE) / divisor + (Long.MIN_VALUE + value % 2) % divisor
    return hash
}

private fun attempts(divisor: Int): String = try {
    "${7 / divisor}"
} catch (failure: ArithmeticException) {
    "zero"
}

fun main() {
    for (divisor in DIVISORS) {
        println("$divisor ${quotients(divisor)} ${remainders(divisor)} ${both(divisor)} ${halves(divisor)} ${scaled(divisor)} ${columns(divisor, 100)} ${wide(divisor.toLong())}")
    }
    println("${wide(Long.MIN_VALUE)} ${wide(-1L)} ${Long.MIN_VALUE / DIVISORS[4]} ${Int.MIN_VALUE / DIVISORS[4]}")
    println("${attempts(0)} ${attempts(-1)} ${attempts(2)}")
}
