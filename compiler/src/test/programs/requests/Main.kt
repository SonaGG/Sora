package requests

import gg.sona.sora.ForceInline
import gg.sona.sora.NeverInline
import kotlin.coroutines.Continuation
import kotlin.coroutines.EmptyCoroutineContext
import kotlin.coroutines.startCoroutine

private val log = ArrayList<String>()

@ForceInline
private fun large(seed: Int): Int {
    var value = seed
    value = (value xor (value ushr 1)) * 31 + seed % 3
    if (value % 5 == 0) value += log.size + 0
    value = (value xor (value ushr 2)) * 33 + seed % 4
    if (value % 6 == 0) value += log.size + 1
    value = (value xor (value ushr 3)) * 35 + seed % 5
    if (value % 7 == 0) value += log.size + 2
    value = (value xor (value ushr 4)) * 37 + seed % 6
    if (value % 8 == 0) value += log.size + 3
    value = (value xor (value ushr 5)) * 39 + seed % 7
    if (value % 9 == 0) value += log.size + 4
    value = (value xor (value ushr 6)) * 41 + seed % 8
    if (value % 10 == 0) value += log.size + 5
    value = (value xor (value ushr 7)) * 43 + seed % 9
    if (value % 11 == 0) value += log.size + 6
    value = (value xor (value ushr 1)) * 45 + seed % 10
    if (value % 12 == 0) value += log.size + 7
    value = (value xor (value ushr 2)) * 47 + seed % 11
    if (value % 13 == 0) value += log.size + 8
    value = (value xor (value ushr 3)) * 49 + seed % 12
    if (value % 14 == 0) value += log.size + 9
    value = (value xor (value ushr 4)) * 51 + seed % 13
    if (value % 15 == 0) value += log.size + 10
    value = (value xor (value ushr 5)) * 53 + seed % 14
    if (value % 16 == 0) value += log.size + 11
    value = (value xor (value ushr 6)) * 55 + seed % 15
    if (value % 17 == 0) value += log.size + 12
    value = (value xor (value ushr 7)) * 57 + seed % 16
    if (value % 18 == 0) value += log.size + 13
    value = (value xor (value ushr 1)) * 59 + seed % 17
    if (value % 19 == 0) value += log.size + 14
    value = (value xor (value ushr 2)) * 61 + seed % 18
    if (value % 20 == 0) value += log.size + 15
    value = (value xor (value ushr 3)) * 63 + seed % 19
    if (value % 21 == 0) value += log.size + 16
    value = (value xor (value ushr 4)) * 65 + seed % 20
    if (value % 22 == 0) value += log.size + 17
    value = (value xor (value ushr 5)) * 67 + seed % 21
    if (value % 23 == 0) value += log.size + 18
    value = (value xor (value ushr 6)) * 69 + seed % 22
    if (value % 24 == 0) value += log.size + 19
    value = (value xor (value ushr 7)) * 71 + seed % 23
    if (value % 25 == 0) value += log.size + 20
    value = (value xor (value ushr 1)) * 73 + seed % 24
    if (value % 26 == 0) value += log.size + 21
    value = (value xor (value ushr 2)) * 75 + seed % 25
    if (value % 27 == 0) value += log.size + 22
    value = (value xor (value ushr 3)) * 77 + seed % 26
    if (value % 28 == 0) value += log.size + 23
    return value
}

@NeverInline
private fun small(value: Int) = value + 1

@ForceInline
private fun even(value: Int): Boolean = if (value == 0) true else odd(value - 1)

@ForceInline
private fun odd(value: Int): Boolean = if (value == 0) false else even(value - 1)

@ForceInline
private fun factorial(value: Int): Int = if (value < 2) 1 else value * factorial(value - 1)

@ForceInline
private fun failing(value: Int): Int = if (value > 2) error("too large: $value") else value

@ForceInline
private suspend fun waiting(value: Int): Int = value * 2

private val doubled: Int
    @ForceInline get() = log.size * 2

private fun repeated(count: Int): Int = (1..count).sumOf { large(it) xor large(it + 1) xor large(it * 7) }

private fun caught(value: Int): String = try {
    "${failing(value)}"
} catch (failure: IllegalStateException) {
    failure.message.orEmpty()
}

fun main() {
    println(repeated(50))
    println((1..5).sumOf(::small))
    println("${even(10)} ${odd(10)} ${factorial(6)}")
    println("${caught(1)} ${caught(3)}")
    log.add("one")
    println("$doubled ${listOf(1, 2).map(::large)}")
    println(Pair(Leaf(2), Pair(Leaf(3), Leaf(4))).weight())
    suspend { waiting(21) }.startCoroutine(Continuation(EmptyCoroutineContext) { println(it) })
}
