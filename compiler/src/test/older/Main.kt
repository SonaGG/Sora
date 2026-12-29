package older

import kotlin.contracts.ExperimentalContracts
import kotlin.contracts.InvocationKind
import kotlin.contracts.contract
import kotlin.reflect.KFunction2

fun main() {
    lateProperties()
    lateVariables()
    references()
    captures()
}

fun lateProperties() {
    val late = Late()
    println(late.describe())
    println(message { late.name.length })
    late.name = "set"
    println(late.describe())
}

fun lateVariables() {
    lateinit var text: String
    val read = { text }
    println(message { read() })
    text = "text"
    println(read())
}

fun references() {
    println(next(createSegmentFunction(), null).id)
    println(next(createSegmentFunction(), Segment(4, null)).id)
    val length: (String) -> Int = String::length
    println(listOf("a", "bcd").map(length))
}

fun captures() {
    var total = 0
    listOf(1, 2, 3).forEach { total += it }
    val result: Int
    once { result = total * 2 }
    println(result)
}

fun message(action: () -> Any?): String? = runCatching(action).exceptionOrNull()?.message

fun createSegmentFunction(): KFunction2<Long, Segment?, Segment> = ::createSegment

fun createSegment(id: Long, previous: Segment?): Segment = Segment(id, previous)

fun next(create: (Long, Segment?) -> Segment, previous: Segment?): Segment = create((previous?.id ?: 0) + 1, previous)

@OptIn(ExperimentalContracts::class)
fun once(action: () -> Unit) {
    contract { callsInPlace(action, InvocationKind.EXACTLY_ONCE) }
    action()
}
