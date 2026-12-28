package deferral

private const val WIDTH = 5
private val empty = IntArray(0)
private val table = intArrayOf(3, 1, 4, 1, 5)
private val origin = Point(WIDTH * 2, -1)
private val names = arrayOf("a", "b")
private val describe = { point: Point -> "${point.x}:${point.y}" }
private var count = 7

fun scale(value: Int): Int = value * WIDTH

fun sizes(): String = "${empty.size} ${names.size}"

fun sum(): Int {
    var total = 0
    for (index in 0 until table.size) total += table[index]
    return total
}

fun replace(value: Int): Int {
    val previous = count
    count = value
    return previous
}

fun overwrite(value: Int) {
    count = value
}

fun current(): Int = count

fun described(): String = describe(origin)
