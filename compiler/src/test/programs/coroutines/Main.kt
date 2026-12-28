package coroutines

import kotlin.coroutines.coroutineContext

fun fibonacci() = sequence {
    var a = 0L
    var b = 1L
    while (true) {
        yield(a)
        val next = a + b
        a = b
        b = next
    }
}

class Tree(val value: Int, val left: Tree? = null, val right: Tree? = null) {
    suspend fun SequenceScope<Int>.visit() {
        left?.run { visit() }
        yield(value)
        right?.run { visit() }
    }
}

suspend fun Queue.sum(count: Int, scale: Double = 0.5): Double {
    var total = 0.0
    var label = ""
    for (index in 0..<count) {
        total += later(index) * scale
        label += later("$index;")
    }
    println(label)
    return total
}

suspend fun Queue.guarded(value: Int): String {
    var state = "start"
    try {
        state = "waiting ${later(value)}"
        if (value == 1) return state
        fail("broken $value")
        state = "unreachable"
    } catch (failure: IllegalStateException) {
        pause()
        state += " caught ${failure.message}"
    } finally {
        pause()
        println("finally $state")
    }
    return state
}

suspend inline fun <T> Queue.surrounded(block: () -> T): T {
    pause()
    try {
        return block()
    } finally {
        println("surrounded")
    }
}

suspend fun Queue.nested(): Int {
    var seen = 0
    listOf(1, 2, 3).forEach { value ->
        seen += surrounded { if (value == 3) return seen else later(value) }
    }
    return -1
}

suspend fun Queue.forward(value: Int): Int = if (value > 5) later(value) else forward(value + 1)

suspend fun context(): String? = coroutineContext[Tag]?.text

suspend fun apply(times: Int, action: suspend (Int) -> Int): Int {
    var value = 1
    repeat(times) { value = action(value) }
    return value
}

suspend fun ready(value: Int): Int = value

suspend fun immediate(count: Int): Int {
    var total = 0
    for (index in 0..<count) total += ready(index)
    return total
}

suspend fun Queue.types(): String {
    val flag = later(true)
    val letter = later('x')
    val small = later(7.toByte())
    val wide = later(1L shl 40)
    val real = later(1.5f)
    val none = later<String?>(null)
    pause()
    return "$flag $letter $small $wide $real $none"
}

fun main() {
    println(fibonacci().take(12).toList())
    val tree = Tree(4, Tree(2, Tree(1), Tree(3)), Tree(6))
    println(sequence { with(tree) { visit() } }.toList())
    println(sequence { yieldAll(listOf(1, 2)); yieldAll(sequenceOf(3)); yield(4) }.sum())
    val queue = Queue()
    queue.launch("sum") { println(sum(4)) }
    queue.launch("scaled") { println(sum(3, 2.0)) }
    queue.launch("guarded") { println(guarded(1)); println(guarded(2)) }
    queue.launch("nested") { println(nested()) }
    queue.launch("failing") { println(fail("uncaught")) }
    queue.launch("forward") { println(forward(0)) }
    queue.launch("context", Tag("tagged")) { println(context()); pause(); println(context()) }
    queue.launch("apply") { println(apply(3) { later(it) + 1 }) }
    queue.launch("immediate") { println(immediate(1000)) }
    queue.launch("types") { println(types()) }
    queue.launch("worker") {
        val worker: Worker<Int> = Doubler(queue)
        println(worker.twice(5))
    }
    queue.launch("traced", Tracing()) { println(later(3)); println(later("text")) }
    val reference: suspend (Int) -> Int = ::ready
    queue.launch("reference") { println(apply(2, reference)) }
    println("started")
    queue.run()
    val iterator = iterator { for (value in 1..3) yield(value * value) }
    while (iterator.hasNext()) println(iterator.next())
}
