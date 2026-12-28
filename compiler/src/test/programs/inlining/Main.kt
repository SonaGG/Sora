package inlining

fun find(values: List<Int>, wanted: Int): String {
    values.forEach { if (it == wanted) return "found $it" }
    return "missing"
}

inline fun <reified T> describe(value: Any?): String = "${T::class.simpleName} ${value is T} ${(value as? T) != null}"

inline fun <T> measured(name: String = "block", block: () -> T): T {
    println("enter $name")
    try {
        return block()
    } finally {
        println("leave $name")
    }
}

inline fun transform(value: Int, first: (Int) -> Int = { it + 1 }, second: (Int) -> Int = { it * 2 }): Int = second(first(value))

inline fun later(crossinline block: () -> String): () -> String = { "later ${block()}" }

inline fun <reified T> collect(vararg values: Any): List<T> {
    val result = ArrayList<T>()
    for (value in values) if (value is T) result.add(value)
    return result
}

inline fun <reified E : Enum<E>> names(): String = enumValues<E>().joinToString { it.name } + enumValueOf<E>("LOW").ordinal

inline val <reified T> T.typeName: String get() = T::class.simpleName.orEmpty()

fun early(limit: Int): Int {
    for (outer in 0..5) {
        measured("loop $outer") {
            if (outer == 1) continue
            if (outer == limit) return outer * 10
            println("body $outer")
        }
    }
    return -1
}

fun nested(): Int {
    val total = measured("outer") {
        val inner = measured("inner") { 20 }
        listOf(1, 2, 3).fold(inner) { sum, value -> if (value == 2) sum else sum + value }
    }
    return total
}

tailrec fun sumTo(value: Int, total: Long = 0): Long = if (value == 0) total else sumTo(value - 1, total + value)

tailrec fun countdown(value: Int) {
    if (value % 500000 == 0) println("at $value")
    if (value > 0) countdown(value - 1)
}

fun compare(left: Double?, right: Double?): String = "${left == right} ${left != null && right != null && left > right}"

fun main() {
    println(find(listOf(1, 2, 3), 2))
    println(find(listOf(1), 2))
    println(describe<String>("x"))
    println(describe<Int>("x"))
    println(describe<List<*>>(null))
    println(measured { "value" })
    println(transform(1))
    println(transform(1, { it * 5 }))
    println(transform(1, { it * 5 }) { it - 2 })
    var count = 0
    val action = later { "${++count}" }
    println(action() + action())
    println(collect<Int>(1, "a", 2, 3.0))
    println(names<Level>())
    println("text".typeName + 1.typeName)
    println(early(3))
    println(nested())
    println(sumTo(1000000, 0))
    countdown(1000000)
    println(compare(-0.0, 0.0))
    println(compare(null, null))
    println(compare(null, 1.0))
    println(compare(Double.NaN, Double.NaN))
    println(compare(2.0, 1.0))
    val source: (Int) -> String = { "converted $it" }
    println(Printer(source).print(4))
    println(4.let { it + 1 }.takeIf { it > 4 }?.run { this * 2 })
    val counts = listOf("a", "bb", "cc").groupBy { it.length }.mapValues { it.value.size }
    println(counts)
    println(listOf(3, 1, 2).sortedBy { -it })
    var step = 1.5f
    step++
    println(step)
}
