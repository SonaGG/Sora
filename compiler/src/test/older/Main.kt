package older

import kotlin.contracts.ExperimentalContracts
import kotlin.contracts.InvocationKind
import kotlin.contracts.contract
import kotlin.coroutines.Continuation
import kotlin.coroutines.EmptyCoroutineContext
import kotlin.coroutines.startCoroutine
import kotlin.reflect.KFunction2

fun main() {
    lateProperties()
    lateVariables()
    references()
    captures()
    conversions()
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

fun conversions() {
    println(complete { leaveConverted() })
    println(complete { countConverted() })
}

fun complete(block: suspend () -> String): String {
    var text = ""
    block.startCoroutine(Continuation(EmptyCoroutineContext) { text = it.getOrThrow() })
    return text
}

suspend inline fun suspended(action: suspend () -> String): String = action()

suspend inline fun converted(action: () -> String): String = suspended(action)

suspend fun leaveConverted(): String {
    converted { return "left" }
    return "stayed"
}

suspend fun countConverted(): String {
    var count = 0
    val text = converted {
        count++
        "counted"
    }
    return "$text $count"
}
