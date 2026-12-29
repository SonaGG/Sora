package suspensions

import kotlin.coroutines.Continuation
import kotlin.coroutines.CoroutineContext
import kotlin.coroutines.EmptyCoroutineContext
import kotlin.coroutines.coroutineContext
import kotlin.coroutines.intrinsics.COROUTINE_SUSPENDED
import kotlin.coroutines.intrinsics.suspendCoroutineUninterceptedOrReturn
import kotlin.coroutines.resume
import kotlin.coroutines.startCoroutine

private var saved: Continuation<Int>? = null
private var waiting: Continuation<Unit>? = null

private suspend fun Gate.width(index: Int): Int {
    val value = pass(index)
    return value + 1
}

private suspend fun Gate.area(index: Int): Int {
    val width = width(index)
    val height = width(index + 1)
    return width * height
}

private suspend fun Gate.total(count: Int): Int {
    var sum = 0
    for (index in 0..<count) sum += area(index) and 0xFFFF
    return sum
}

private suspend fun Gate.mixed(count: Int): String {
    var number = 1L
    var ratio = 0.5
    var single = 1.5f
    var letter = 'a'
    var isOdd = false
    var text = "x"
    val seen = ArrayList<Any?>()
    for (index in 0..<count) {
        val created = List(3) { "$index$it" }
        number += pass(number) % 7
        ratio += pass(ratio) / 8
        single = pass(single) + 0.25f
        letter = pass(letter) + 1
        isOdd = !pass(isOdd)
        text = pass(created[index % 3]) + size(text)
        seen.add(if (index % 2 == 0) pass(created) else pass(null))
    }
    return "$number $ratio $single $letter $isOdd $text ${seen.size} ${seen.last()} ${seen.first()}"
}

private suspend fun Gate.guarded(count: Int): String {
    val log = StringBuilder()
    for (index in 0..<count) {
        try {
            log.append(check(if (index % 3 == 1) -index else index)).append(' ')
        } catch (failure: IllegalArgumentException) {
            touch()
            log.append(failure.message).append(' ')
        } finally {
            log.append(width(index)).append(';')
        }
    }
    return log.toString()
}

private suspend inline fun <T> Gate.surrounded(block: () -> T): T {
    touch()
    try {
        return block()
    } finally {
        touch()
    }
}

private suspend fun Gate.nested(limit: Int): Int {
    var sum = 0
    for (index in 0..<limit) sum += surrounded { if (index == 9) return sum else pass(index) }
    return -sum
}

private suspend fun named(gate: Gate): String {
    val first = coroutineContext[Name]?.text
    val width = gate.width(4)
    return "$first$width${coroutineContext[Name]?.text}"
}

private suspend fun names(gate: Gate): String = named(gate) + gate.pass("-") + named(gate)

private suspend fun drain(source: Source, count: Int): Int {
    var sum = 0
    repeat(count) { sum += source.next() }
    return sum
}

private suspend fun each(count: Int, action: suspend (Int) -> Int): Int {
    var sum = 0
    for (index in 0..<count) sum += action(index)
    return sum
}

private suspend fun twice(value: Int): Int = value * 2

private suspend fun direct(value: Int): Int = suspendCoroutineUninterceptedOrReturn { continuation ->
    if (value % 5 != 0) return@suspendCoroutineUninterceptedOrReturn value
    saved = continuation
    COROUTINE_SUSPENDED
}

private suspend fun discarding(value: Int) {
    suspendCoroutineUninterceptedOrReturn<Int> { continuation ->
        if (value % 5 != 0) return@suspendCoroutineUninterceptedOrReturn value
        saved = continuation
        COROUTINE_SUSPENDED
    }
}

private suspend fun pausing(value: Int): Unit = suspendCoroutineUninterceptedOrReturn { continuation ->
    if (value % 5 != 0) return@suspendCoroutineUninterceptedOrReturn Unit
    waiting = continuation
    COROUTINE_SUSPENDED
}

private suspend fun directs(count: Int): Int {
    var sum = 0
    for (index in 1..count) {
        val kept = "kept$index"
        sum += direct(index) + kept.length
    }
    return sum
}

private suspend fun forgotten(gate: Gate, count: Int): List<Int> {
    val sizes = ArrayList<Int>()
    for (index in 0..<count) {
        val block = IntArray(50) { index }
        sizes.add(gate.pass(block).sum() / 50)
    }
    return sizes
}

private suspend fun deep(gate: Gate, depth: Int): Int = if (depth == 0) gate.pass(1) else deep(gate, depth - 1) + gate.pass(1)

private suspend fun described(gate: Gate, count: Int): String {
    val texts = ArrayList<String>()
    for (index in 0..<count) {
        val kept = List(4) { "$index" }
        texts.add(gate.pass("$index") + kept.joinToString("") + gate.size(kept.first()) + coroutineContext[Name]?.text)
    }
    return texts.joinToString(" ")
}

private fun resumeAll() {
    while (true) {
        val continuation = saved
        val pause = waiting
        saved = null
        waiting = null
        if (continuation == null && pause == null) return
        continuation?.resume(100)
        pause?.resume(Unit)
    }
}

private fun launch(context: CoroutineContext = EmptyCoroutineContext, block: suspend () -> Any?) =
    block.startCoroutine(object : Continuation<Any?> {
        override val context: CoroutineContext get() = context

        override fun resumeWith(result: Result<Any?>) = println(result.fold({ "$it" }, { "${it::class.simpleName}: ${it.message}" }))
    })

private fun check(period: Int) {
    val gate = Gate(period)
    val counting = Counting()
    println("period $period")
    launch { gate.total(300) }
    gate.run()
    launch { gate.mixed(20) }
    gate.run()
    launch { gate.guarded(10) }
    gate.run()
    launch { "${gate.nested(5)} ${gate.nested(20)}" }
    gate.run()
    launch(Name("n") + counting) { names(gate) + names(gate) }
    gate.run()
    println("${counting.intercepted} ${counting.resumed} ${counting.released}")
    launch { "${drain(Counter(), 50)} ${drain(Gated(gate, Counter()), 50)} ${drain(Gated(gate, Gated(gate, Counter())), 50)}" }
    gate.run()
    launch { "${each(10) { it + 1 }} ${each(10) { gate.pass(it) }} ${each(10, ::twice)} ${each(10) { gate.width(it) }}" }
    gate.run()
    launch { gate.check(-1) + gate.check(-2) }
    gate.run()
    launch { forgotten(gate, 40).sum() }
    gate.run()
    launch { deep(gate, 60) }
    gate.run()
    suspend { described(gate, 12) }.startCoroutine(Allocating())
    gate.run()
    println(gate.suspensions)
}

private fun numbers(count: Int) = sequence {
    for (index in 0..<count) {
        if (index % 4 == 3) yieldAll(listOf(index, -index)) else yield(index)
    }
}

fun main() {
    listOf(1, 2, 3, 7, 1_000_000).forEach(::check)
    launch { directs(23) }
    resumeAll()
    for (value in 4..5) {
        launch { discarding(value) }
        launch { listOf<Any?>(discarding(value), "discarded") }
        resumeAll()
        launch { pausing(value) }
        resumeAll()
    }
    val idle = Gate(Int.MAX_VALUE)
    launch { idle.total(100_000) }
    launch { idle.nested(8) }
    println("${numbers(50).sum()} ${numbers(9).toList()}")
}
