package defaults

fun area(width: Int, height: Int = width * 2, label: String = "a$height") = "$label:${width * height}"

fun Int.plusMore(more: Int = 3) = this + more

open class Greeter(val name: String = "nobody", val times: Int = name.length) {
    open fun greet(greeting: String = "hi $name", mark: Char = '.') = "$greeting$mark"
}

class Loud(name: String) : Greeter(name) {
    override fun greet(greeting: String, mark: Char) = greeting + mark + mark
}

interface Sized {
    fun size(factor: Int = 4): Int
}

class Box(val side: Int) : Sized {
    override fun size(factor: Int) = side * factor
    fun grow(by: Int = side, again: Boolean = true): Box = if (again) Box(side + by).grow(again = false) else Box(side + by)
}

fun main() {
    println(area(2))
    println(area(2, 5))
    println(area(2, label = "z"))
    println(area(height = 1, width = 9))
    println(4.plusMore())
    println(4.plusMore(1))
    println(Greeter().greet())
    println(Greeter().times)
    println(Greeter(times = 2).times)
    println(Loud("ann").greet())
    println(Loud("ann").greet(mark = '!'))
    val greeter: Greeter = Loud("bob")
    println(greeter.greet("yo"))
    println(Box(3).size())
    val sized: Sized = Box(5)
    println(sized.size())
    println(Box(1).grow().side)
}
