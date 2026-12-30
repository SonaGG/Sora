package growing

private fun box(value: Any?): Any? = value

private fun edges(first: Int): String {
    val boxes: List<Any?> = listOf(first.toByte(), first.toShort(), first.toChar(), first, first.toLong(), first % 2 == 0)
    return boxes.joinToString(" ") { if (it is Char) it.code.toString() else it.toString() } + " " + boxes.sumOf { it.hashCode() }
}

private fun same(left: Any?, right: Any?): Boolean = left == right

private fun hashes(values: List<Any>): Boolean {
    val before = values.map { it.hashCode() }
    val churn = List(20000) { Point(it, it) }
    return churn.size == 20000 && values.map { it.hashCode() } == before
}

private fun find(values: Array<Any?>, wanted: Any?): Int {
    for (index in values.indices) if (values[index] == wanted) return index
    return -1
}

fun main() {
    val stack = Stack()
    repeat(1000) { stack.push(it, if (it % 3 == 0) null else Point(it, -it)) }
    println("${stack.size} ${stack.sum()} ${stack.last()}")
    repeat(990) { stack.pop() }
    println("${stack.size} ${stack.sum()} ${stack.last()}")

    val steps = Steps()
    repeat(500) { steps.push(it * 3) }
    println("${steps.size} ${steps.sum()} ${steps.capacity}")

    val limited = Limited(20)
    println((0..<20).joinToString(" ") { limited.add(it.toLong()).toString() })
    println(runCatching { limited.add(1) }.exceptionOrNull()?.message)
    println(limited.total())

    for (first in listOf(-32769, -129, -128, -1, 0, 1, 127, 128, 255, 256, 65535)) println(edges(first))

    val plain = List(64) { Plain() }
    println(hashes(plain))
    println(plain.toHashSet().size)
    println(plain.all { same(it, it) } && !same(plain[0], plain[1]) && !same(plain[0], null))
    println("${same(null, null)} ${same(null, plain[0])} ${same(Point(1, 2), Point(1, 2))} ${same(Point(1, 2), plain[0])}")
    println("${same(box(5), 5)} ${same(box(5), 5L)} ${same(box('a'), 'a')} ${same(box(500), 500)} ${same("ab", box("a" + "b"))}")

    val mixed = arrayOf(null, plain[3], Point(3, 4), 7, 7L, "seven", plain[5])
    println(listOf(null, plain[3], Point(3, 4), 7, 7L, "seven", plain[5], plain[6]).joinToString(" ") { find(mixed, it).toString() })

    val lists = List(50) { ArrayList<Any?>() }
    repeat(5000) { lists[it % 50].add(if (it % 2 == 0) it else Point(it, 1)) }
    println(lists.sumOf { list -> list.sumOf { if (it is Point) it.x + it.y else it as Int } })
}
