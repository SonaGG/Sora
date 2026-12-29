package constants

fun countdown(depth: Int, step: Int): Int = if (depth <= 0) depth else countdown(depth - step, step)

fun same(value: Int, unused: Long) = value * 2 + unused.toInt()

fun different(value: Int) = value * 3

fun referenced(value: Int) = value + 100

fun divide(value: Int, by: Int) = value / by

fun main() {
    val grid = Grid(256, 2)
    println("${grid.columns} ${grid.isWide} ${grid.scale} ${(0..600 step 97).map(grid::index)}")
    println(List(3) { Mixed(it, 0.5) }.sumOf { it.value * it.ratio })
    val early = Early()
    println("${early.seen} ${early.own} ${early.limit}")
    val branching = listOf(true, false).map(::Branching)
    branching.last().changes++
    println(branching.map { "${it.number} ${it.changes}" })
    println(listOf(false, true).map { Partial(it).depth })
    println("${Settings.volume} ${1 / Settings.factor} ${Settings.broken == Settings.broken} ${Settings.letter} ${Settings.flag}")
    println("${Settings.large} ${Settings.tiny} ${Settings.measured}")
    println("${countdown(10, 3)} ${same(4, 5L)} ${same(4, 5L)} ${different(1)} ${different(2)}")
    println(listOf(1, 2).map(::referenced) + referenced(7))
    println(listOf(Square(), Triangle()).map { it.area(6, 5) })
    println(runCatching { divide(8, 0) }.exceptionOrNull() is ArithmeticException)
}
