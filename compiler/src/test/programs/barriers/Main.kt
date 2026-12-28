package barriers

fun <T : Any> required(value: Any?) = value as T

fun <T> present(value: T) = value as (T & Any)

fun <T> fill(slot: Slot<T>, value: T) {
    slot.content = value
}

fun missing(cast: () -> Any?) {
    try {
        println(cast())
    } catch (failure: NullPointerException) {
        println("missing")
    }
}

@Suppress("UNCHECKED_CAST")
fun <T> forged(value: Any?) = value as T

@Suppress("UNCHECKED_CAST")
fun main() {
    val lengths = Lengths() as Set<Any?>
    println(listOf("abc", "ab", 3, null).map { it in lengths })
    val squares = Squares() as Map<Any?, Any?>
    println(listOf(4, "4", null).map { squares[it] })
    println(listOf(4, "4", null).map(squares::containsKey))
    println((Captain() as Named).name)
    missing { required<String>(null) }
    missing { required<String>("present") }
    missing { present<String?>(null) }
    missing { present<String?>("present") }
    val counters = listOf(Counter(), DoubleCounter())
    for (counter in counters) {
        val before = counter.content
        fill(counter, 40)
        println(before + counter.content + (counter as Counted).content)
    }
    val absent: Int? = forged<Int>(null)
    println(absent)
}
