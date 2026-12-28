package inheritance

interface Shape {
    val name: String
    fun area(): Int
    fun describe() = "$name: ${area()}"
}

interface Scaled {
    val scale: Int get() = 1
    fun scaled() = scale * 100
}

abstract class Base(protected val id: Int, tag: Byte) : Shape {
    val tag: Byte = tag
    var calls = 0

    open fun next(): Int {
        calls++
        return id + calls
    }

    override fun toString() = "Base$id"
}

open class Square(val side: Int) : Base(side * 10, 1), Scaled {
    override val name: String get() = "square"
    override fun area() = side * side
    override fun next() = super.next() * 2
}

class Tile(side: Int, val color: String) : Square(side) {
    override val name = "tile $color"
    override val scale = 3
    override fun next() = super.next() + 1
}

class Circle(val radius: Int) : Base(1, 2) {
    override val name get() = "circle"
    override fun area() = 3 * radius * radius
    override fun describe() = "round " + super.describe()
}

abstract class Processor<T> {
    abstract fun process(value: T): T
    fun twice(value: T) = process(process(value))
}

class Doubler : Processor<Int>() {
    override fun process(value: Int) = value * 2
}

class Exclaimer : Processor<String>() {
    override fun process(value: String) = "$value!"
}

class Version(val number: Int) : Comparable<Version> {
    override fun compareTo(other: Version) = number - other.number
}

fun <T : Comparable<T>> largest(a: T, b: T) = if (a > b) a else b

class A1 : Scaled
class A2
class A3 : Scaled
class A4
class A5 : Scaled
class A6
class A7 : Scaled

fun make(index: Int): Any = when (index) {
    0 -> A1()
    1 -> A2()
    2 -> A3()
    3 -> A4()
    4 -> A5()
    5 -> A6()
    6 -> A7()
    7 -> Square(2)
    8 -> Tile(2, "blue")
    9 -> Circle(2)
    10 -> "text"
    11 -> 5
    else -> 6L
}

fun classify(value: Any?): String {
    var result = ""
    if (value is Scaled) result += "S" + value.scale
    if (value is Base) result += "B" + value.next()
    if (value is Square) result += "Q"
    if (value is Tile) result += "T" + value.color
    if (value !is Shape) result += "-"
    if (value is String) result += value.length
    if (value is Int) result += value + 1
    if (value is Long?) result += "L"
    if (value is A4) result += "4"
    return result
}

fun main() {
    var index = 0
    while (index < 13) {
        println(classify(make(index)))
        index++
    }
    println(classify(null))
    index = 7
    while (index < 10) {
        val shape = make(index) as Shape
        println(shape.describe())
        println(shape)
        index++
    }
    println((make(8) as Scaled).scaled())
    println((make(0) as? Shape)?.name)
    println((make(7) as? Shape)?.name)
    println((make(11) as Int) + 1)
    println(make(11) as? String)
    println(Doubler().twice(5))
    println(Exclaimer().twice("hey"))
    println(largest(Version(3), Version(9)).number)
    println(largest(4, 2))
    println(largest("abc", "abd"))
    println(Tile(1, "red").tag)
}
