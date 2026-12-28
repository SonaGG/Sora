package inheritance

fun <T : Comparable<T>> largest(a: T, b: T) = if (a > b) a else b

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
