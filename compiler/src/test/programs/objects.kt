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

class Item(val id: Int, var next: Item?)

object Registry {
    private var head: Item? = null
    var size = 0
        private set

    init {
        println("registry")
    }

    fun add(id: Int) {
        head = Item(id, head)
        size++
    }

    fun total(): Int {
        var sum = 0
        var item = head
        while (item != null) {
            sum += item.id
            item = item.next
        }
        return sum
    }
}

object Counter {
    var value = 7
    fun next() = ++value
}

object Empty {
    override fun toString() = "Empty"
}

class Service private constructor(val id: Int) {
    init {
        println("service $id")
    }

    companion object {
        private var created = trace("companion", 0)
        const val NAME = "svc"
        fun create() = Service(++created)
    }
}

class Watched {
    companion object {
        init {
            println("watched")
        }
    }
}

interface Greeter {
    fun greet(): String
}

object English : Greeter {
    override fun greet() = "hello"
}

object Loud : Greeter {
    val base: Greeter = English
    override fun greet() = base.greet() + "!"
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
}
