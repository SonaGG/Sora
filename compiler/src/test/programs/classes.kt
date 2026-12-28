package classes

class Point(val x: Int, var y: Int) {
    val sum get() = x + y
    fun moved(by: Int) = Point(x + by, y + by)
    override fun toString() = "($x, $y)"
}

class Mixed(val flag: Boolean, val long: Long, val byte: Byte, val name: String, val short: Short, val char: Char, val real: Double)

class Node(val value: Int, var next: Node?)

class Counter(start: Int) {
    var count = start
        private set
    private val history: Counter? = if (start > 0) Counter(start - 1) else null

    init {
        count += 10
    }

    constructor(text: String) : this(text.length) {
        count *= 2
    }

    fun depth(): Int = if (history == null) 1 else 1 + history.depth()
}

class Outer(val name: String) {
    inner class Inner(val id: Int) {
        inner class Deep {
            fun path() = "$name/$id"
        }

        fun rename() = Outer("$name$id")
    }

    class Nested(val value: Int?)
}

class Plain

class Holder<T>(var item: T) {
    fun swap(other: T): T {
        val old = item
        item = other
        return old
    }
}

data class Person(val name: String, val age: Int, val boss: Person? = null)

data class Pair2(val a: Any?, val b: Long)

fun build(count: Int): Node? {
    var head: Node? = null
    var index = 0
    while (index < count) {
        head = Node(index, head)
        index++
    }
    return head
}

fun sum(head: Node?): Int {
    var node = head
    var total = 0
    while (node != null) {
        total += node.value
        node = node.next
    }
    return total
}

fun main() {
    val point = Point(1, 2)
    point.y += 5
    println(point)
    println(point.moved(3).sum)
    val mixed = Mixed(true, 1L shl 40, -3, "mixed", 300, 'q', 2.5)
    println("${mixed.flag} ${mixed.long} ${mixed.byte} ${mixed.name} ${mixed.short} ${mixed.char} ${mixed.real > 2.4}")
    println(sum(build(200)))
    println(Counter(3).count)
    println(Counter("four").count)
    println(Counter(5).depth())
    val inner = Outer("out").Inner(7)
    println(inner.Deep().path())
    println(inner.rename().name)
    println(Outer.Nested(4).value)
    println(Outer.Nested(null).value)
    val plain = Plain()
    val hash = plain.hashCode()
    build(50)
    println(hash == plain.hashCode())
    println(plain == Plain())
    println(plain == plain)
    val text = plain.toString()
    println("${text[0]}${text[7]}${text[8]}${text[13]}")
    val holder = Holder(1)
    println(holder.swap(2) + holder.item)
    val words = Holder<String?>("a")
    println(words.swap(null))
    println(words.item)
    val ann = Person("Ann", 40)
    val bob = Person("Bob", 30, ann)
    println(bob == Person("Bob", 30, Person("Ann", 40)))
    println(bob == bob.copy(age = 31))
    println(bob.copy(name = "Rob").name + bob.component2() + bob.boss?.name)
    println(Pair2("x", 5))
    println(Pair2(null, 6).hashCode())
    println(Pair2("x", 5).hashCode() == Pair2("x", 5).hashCode())
    println(Pair2(ann.name, 1) == Pair2("Ann", 1))
}
