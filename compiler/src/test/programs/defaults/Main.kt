package defaults

fun area(width: Int, height: Int = width * 2, label: String = "a$height") = "$label:${width * height}"

fun Int.plusMore(more: Int = 3) = this + more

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
