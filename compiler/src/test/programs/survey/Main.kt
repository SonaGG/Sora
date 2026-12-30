package survey

import gg.sona.sora.NeverInline

private const val COUNT = 1000
private var kept: Any? = null
private var made: Any? = null

@NeverInline
private fun read(cell: Cell): Int = cell.value

@NeverInline
private fun make(value: Int): Cell = Cell(value)

@NeverInline
private fun keep(value: Int) {
    kept = Shared(value)
}

@NeverInline
private fun store(value: Int) {
    made = make(value)
}

@NeverInline
private fun push(stack: Stack, value: Int) {
    stack.top = Node(value, stack.top)
}

@NeverInline
private fun confined(value: Int): Int {
    val cell = Cell(value)
    return read(cell) + cell.value
}

@NeverInline
private fun returned(value: Int): Int = read(make(value))

@NeverInline
private fun accumulated(count: Int): Int {
    val stack = Stack(null)
    repeat(count) { push(stack, it) }
    return stack.sum()
}

@NeverInline
private fun removed(value: Int): Int = Point(value, 1).let { it.x + it.y }

@NeverInline
private fun compared(first: Point, second: Point): Boolean = first == second

@NeverInline
private fun identical(first: Marker, second: Marker): Boolean = first === second

fun main() {
    var sum = 0
    for (index in 0..<COUNT) {
        sum += confined(index) + returned(index) + removed(index)
        keep(index)
        store(index)
        if (compared(Point(index, 1), Point(1, index))) sum++
        if (identical(Marker(index), Marker(sum))) sum++
    }
    println(sum + accumulated(COUNT))
    println((kept as Shared).value + (made as Cell).value)
}
