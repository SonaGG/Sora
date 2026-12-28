package objects

val first = trace("first", 1)
var second = first + 1
const val LIMIT = 50
val label = "label"
var text: String = "initial"
var node: Item? = null
private lateinit var late: String
val doubled get() = second * 2

fun trace(name: String, value: Int): Int {
    println("init $name")
    return value
}

fun main() {
    println("main")
    println(second)
    second = 10
    println(doubled)
    println(LIMIT)
    println(label)
    text += "+"
    println(text)
    late = "late"
    println(late)
    var index = 0
    while (index < 100) {
        Registry.add(index)
        node = Item(index, node)
        index++
    }
    println(Registry.size)
    println(Registry.total())
    println(node!!.next!!.id)
    println(Counter.next())
    println(Counter.next())
    println(Empty)
    println(Service.create().id)
    println(Service.create().id)
    println(Service.NAME)
    Watched()
    Watched()
    var greeter: Greeter = Loud
    println(greeter.greet())
    greeter = English
    println(greeter.greet())
    println(Quiet)
    println(Quiet.volume)
}
