package captured

import kotlin.coroutines.EmptyCoroutineContext
import kotlin.coroutines.startCoroutine

private val counter = run {
    var count = 0
    { ++count }
}

fun main() {
    lambdas()
    functions()
    objects()
    coroutines()
    parameters()
    lateness()
    println("counter ${counter()} ${counter()}")
    println("tally ${Tally().run { add(2); add(3); total() }}")
}

private fun lambdas() {
    var seen = 0
    val items = listOf(1, 2, 3).asSequence().map { seen += it; it * 2 }.toList()
    val later = { seen += 10 }
    later()
    later()
    println("lambdas $items $seen")
    var text = ""
    listOf("a", "b").forEach { part -> twice { text += part } }
    println("nested $text")
}

private fun functions() {
    var runs = 0
    fun count(): Int = ++runs
    val reference = ::count
    reference()
    count()
    reference()
    println("functions $runs")
    var depth = 0L
    fun descend(level: Int) {
        depth += level
        if (level > 0) descend(level - 1)
    }
    descend(4)
    println("recursive $depth")
}

private fun objects() {
    var closed = false
    val resource = object : AutoCloseable {
        override fun close() {
            closed = !closed
        }
    }
    resource.close()
    println("objects $closed")
}

private fun coroutines() {
    var steps = 0
    val block: suspend () -> Int = {
        steps++
        val inner: suspend () -> Unit = { steps += 5 }
        inner()
        steps
    }
    block.startCoroutine(Outcome(EmptyCoroutineContext) { println("coroutine $it") })
    println("coroutines $steps")
}

private fun parameters(limit: Int = run { var size = 1; val grow = { size *= 7 }; grow(); grow(); size }) {
    val value: Int
    run { value = limit + 1 }
    println("parameters $limit $value")
}

private fun lateness() {
    lateinit var name: String
    val assign = { name = "assigned" }
    println("late ${runCatching { name }.exceptionOrNull()?.message}")
    assign()
    println("late $name")
    val tally = Tally()
    println("late ${runCatching { tally.label }.exceptionOrNull()?.message} ${tally.isLabelled}")
    tally.label = "tally"
    println("late ${tally.label} ${tally.isLabelled}")
}

private inline fun twice(crossinline action: () -> Unit) {
    val run = { action() }
    run()
    run()
}
