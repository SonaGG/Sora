package listloops

import kotlin.coroutines.Continuation
import kotlin.coroutines.EmptyCoroutineContext
import kotlin.coroutines.resume
import kotlin.coroutines.startCoroutine
import kotlin.coroutines.suspendCoroutine

private var waiting: Continuation<Unit>? = null

private fun sum(values: Iterable<Int>): Int {
    var result = 0
    for (value in values) result = result * 3 + value
    return result
}

private fun joined(values: Collection<String?>): String {
    var result = ""
    for (value in values) {
        if (value == null) continue
        if (value == "stop") break
        result += value
    }
    return result
}

private fun pairs(first: List<Int>, second: List<Int>): Int {
    var result = 0
    for (left in first) for (right in second) if (left != right) result += left * right
    return result
}

private fun total(scores: List<Score>): Int {
    var result = 0
    for ((index, score) in scores.withIndex()) result += index * score.points
    for (score in scores) result += score.points
    return result
}

private fun growing(values: MutableList<Int>, limit: Int): String = try {
    for (value in values) if (value < limit) values.add(value + 10)
    "finished ${values.size}"
} catch (failure: ConcurrentModificationException) {
    "modified ${values.size}"
}

private fun removing(values: MutableList<Int>): String {
    val iterator = values.iterator()
    while (iterator.hasNext()) if (iterator.next() % 2 == 0) iterator.remove()
    return values.toString()
}

private suspend fun pausing(values: List<String>): String {
    var result = ""
    for (value in values) {
        suspendCoroutine { waiting = it }
        result += value
    }
    return result
}

private fun drive(values: List<String>): String {
    var answer = "unfinished"
    suspend { pausing(values) }.startCoroutine(Continuation(EmptyCoroutineContext) { answer = it.getOrThrow() })
    while (true) (waiting ?: break).also { waiting = null }.resume(Unit)
    return answer
}

fun main() {
    val numbers = MutableList(6) { it + 1 }
    val sources = listOf(numbers, listOf(1, 2, 3), emptyList(), numbers.subList(1, 4), Countdown(4), setOf(5, 6), arrayListOf(7))
    println(sources.map(::sum))
    println(joined(arrayListOf("a", null, "b", "stop", "c")) + joined(listOf("d", null)) + joined(setOf("e")))
    println(pairs(numbers, numbers.toList()) + pairs(numbers, listOf(1, 9)))
    println(total(arrayListOf(Score(4), Score(5), Score(6))) + total(listOf(Score(1), Score(2))))
    println(growing(arrayListOf(1, 2), 5))
    println(growing(arrayListOf(1, 2), 0))
    println(growing(arrayListOf(9, 1), 5))
    println(removing(numbers.toMutableList()))
    println(numbers.filter { it > 2 }.map { it * it }.fold(0) { result, value -> result * 2 + value })
    println(numbers.sumOf { it.toLong() } + numbers.count { it % 2 == 0 } + numbers.maxOf { it })
    println(drive(arrayListOf("x", "y", "z")) + drive(listOf("p", "q")) + drive(emptyList()))
    val nested = List(3) { row -> MutableList(row + 1) { "$row$it" } }
    nested.forEach { line -> line.forEach { print("$it ") } }
    println()
    nested.forEach { it.clear() }
    println(nested.flatten().size)
}
