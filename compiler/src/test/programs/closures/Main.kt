package closures

fun interface Transform {
    fun apply(value: Int): Int
}

fun repeatTwice(value: Int, action: (Int) -> Int): Int = action(action(value))

fun counter(): () -> Int {
    var count = 0
    return { ++count }
}

fun increment(value: Int): Int = value + 1

fun describe(block: StringBuilder.() -> Unit): String = StringBuilder().apply(block).toString()

fun main() {
    val first = counter()
    val second = counter()
    first()
    first()
    println("${first()} ${second()}")
    println(repeatTwice(3, ::increment))
    println(repeatTwice(3) { it * it })
    val offset = "abcd".length
    println(Transform { it + offset }.apply(1))
    val shape = Shape("square", 4)
    println(shape.describer()())
    println(listOf(shape, Shape("line", 1)).map(Shape::name))
    println(listOf(3, 1, 2).sortedByDescending { it })
    val bound = shape::scaled
    println(bound(3))
    println(listOf("a", "b").mapIndexed { index, text -> text.repeat(index + 1) })
    println(describe { append("x"); append(offset) })
    fun factorial(value: Int): Long = if (value < 2) 1 else value * factorial(value - 1)
    println(factorial(15))
    fun outer(depth: Int): String {
        fun inner(text: String): String = "$text$depth$offset"
        return inner("i") + if (depth == 0) "" else outer(depth - 1)
    }
    println(outer(2))
    var total = 0
    class Adder(val step: Int) {
        fun run() {
            total += step + offset
        }

        inner class Nested {
            fun both() {
                run()
                total += step
            }
        }
    }
    Adder(1).run()
    Adder(2).Nested().both()
    println(total)
    val greeter = object : Greeter("hi") {
        override fun greet(): String = "$greeting $offset ${super.greet()}"
    }
    println(greeter.greet())
    val lazyValue by lazy { total * 2 }
    println(lazyValue + lazyValue)
    val nullable: ((Int) -> Int)? = if (offset > 100) null else { value -> value - offset }
    println(nullable?.invoke(10))
    println(sequenceOfSquares(5).toList())
    println(Shape::name.name)
}

fun sequenceOfSquares(limit: Int): Sequence<Int> = generateSequence(1) { it + 1 }.map { it * it }.take(limit)
