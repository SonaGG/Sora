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

fun main() {
    println(greeting)
    println(object : Named() {
        override val name get() = "literal"
    }.greet())
    println(arrayOf("a", "b").joined())
    println(count())
}
