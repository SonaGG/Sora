package locals

val greeting: String = "[initial] "
    get() = field + object : Named() {
        override val name = "getter"
            get() = field.uppercase()
    }.greet()

fun Array<String>.joined() = object {
    fun run() = object {
        fun run() = this@joined.joinToString("+")
    }.run()
}.run()

fun count(): Int {
    var total = 0
    object : Task({ total += 3 }) {}.run()
    class Repeated : Task({ total += 4 })
    repeat(2) { Repeated().run() }
    return total
}

fun <A, B : Any> nested(first: A, second: B): String {
    fun <C> inner(third: C): String {
        class Local : Source<Map<B, C>> {
            override val initial get() = mapOf(second to third)

            override fun read(prefix: String, value: Map<B, C>) = prefix + first + value
        }
        val run = { Local().read() + Local().identity(emptyMap()) }
        return run()
    }
    return inner(3)
}

inline fun <reified T> negated(value: T): Any? = when (value) {
    is Float -> -value
    is Double -> -value
    else -> null
}

fun firstOuter(): String {
    var first: Any? = null
    val text = StringBuilder()
    for (round in arrayOf("1", "2", "3")) {
        class Outer {
            inner class Inner {
                fun describe() = round

                fun again() = Outer().Inner().describe()

                inner class Deep {
                    fun both() = round + describe()
                }
            }
        }
        if (first == null) first = Outer()
        val inner = (first as Outer).Inner()
        text.append('|').append(inner.describe()).append(inner.again()).append(inner.Deep().both())
    }
    return text.toString()
}

fun main() {
    println(greeting)
    println(object : Named() {
        override val name get() = "literal"
    }.greet())
    println(arrayOf("a", "b").joined())
    println(count())
    println(Workshop("shop").work())
    println(reveal())
    println(nested("a", 'b'))
    println(TextReader().read() + TextReader().read("["))
    println(TextReader().pick("x") + TextReader().pick(4))
    println(listOf(negated(1.5), negated(2.5f), negated("c")))
    println(firstOuter())
}
