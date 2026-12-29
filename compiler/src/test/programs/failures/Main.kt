package failures

import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.addressOf
import kotlinx.cinterop.usePinned

lateinit var missing: String

@OptIn(ExperimentalForeignApi::class)
fun locatesText() = println("text".usePinned { it.addressOf(0) } == null)

fun box(value: Int): Any? = if (value == 0) null else Box(value)

fun castsWrongly() {
    println(box(1) as Marker)
}

fun castsNull() {
    println(box(0) as Box)
}

fun readsTooEarly() {
    println(missing)
}

fun throws() {
    if (box(0) == null) throw IllegalStateException("state ${Box(3).value}")
}

fun divides() {
    println("before")
    println(1 / "".length)
}

fun comparesNumbers() {
    val nan = 0.0 / "".length
    val same = Measure(nan, 1f).equals(Measure(nan, 1f))
    val zeros = Measure(0.0, 1f).equals(Measure(-0.0, 1f))
    throw IllegalStateException("$same $zeros ${Measure(2.5, 1f).hashCode()}")
}

@Suppress("UNCHECKED_CAST")
fun <T> forged(value: Any) = value as T

fun compareLengths(first: String, second: String) = first.length - second.length

fun castsGenerically() {
    val unit: Any = forged<Unit>(Box(0))
    check(unit === Unit)
    check(listOf("three", "one").sortedWith(::compareLengths).first() == "one")
    println(forged<String>(Box(1)).length)
}

@OptIn(kotlin.experimental.ExperimentalNativeApi::class)
fun asserts() {
    var evaluations = 0
    assert(++evaluations == 0) { "evaluated $evaluations" }
    println("evaluated $evaluations")
}
