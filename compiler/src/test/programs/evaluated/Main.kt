package evaluated

private fun churn(): Int = (0..<20_000).sumOf { Point(it, 1).y }

fun main() {
    println(Tile.entries.map { "$it ${it.isWalkable} ${it.cost} ${it.drag} ${it.doubled} ${it.visits}" })
    Tile.WALL.visits += 3
    println("${Tile.WALL.visits} ${Tile.valueOf("SWAMP").ordinal} ${Shape.entries.map(Shape::describe)} ${Shape.largest}")
    println("${Point.LINKED.next === Point.ORIGIN} ${Point.ORIGIN.next} ${Point.LINKED.x}")
    println("${Tables.squares.sum()} ${Tables.bits.toList()} ${Tables.halves.toList()} ${Tables.mixed.toList()}")
    println("${Tables.points.map { it.x * 10 + it.y }} ${Tables.names.toList()} ${Tables.unsigned}")
    Registry.total = 20
    Registry.names += "early"
    Tables.squares[3] = -1
    println("${Dependent.seen} ${Dependent.size} ${Dependent.first} ${Dependent.fixed}")
    println("${Registry.total} ${Changing.before} ${Registry.total}")
    println("before loud")
    println(Loud.value)
    println("${Second.own} ${First.own} ${First.other}")
    println(runCatching { Failing.limit }.exceptionOrNull() != null)
    println("$one $two $text $sum $ratio ${count()}")
    repeat(200) {
        Registry.names += "name $it"
        Registry.counts[it] = Point(it, it)
        Tables.points[it % 5] = Point(it, -it)
        Point.ORIGIN.next = Point(it, it * 2)
        changed = Point(changed.y, it)
    }
    println(churn())
    println("${Registry.names.size} ${Registry.names.last()} ${Registry.counts.values.sumOf { it.x }} ${Tables.points.map { it.y }}")
    println("${Point.ORIGIN.next?.y} ${changed.x} ${changed.y} ${Point.LINKED.next?.next?.x}")
}
