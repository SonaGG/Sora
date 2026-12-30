package lifting

private fun values(size: Int) = IntArray(size) { it * 37 % 101 }

private fun extras(grid: Grid, rounds: Int): Long {
    var sum = grid.gap.toLong()
    for (round in 0..<rounds) {
        if (grid is WideGrid) sum += grid.extra * round else sum -= grid.gap
    }
    return sum
}

private fun missing(grid: Grid?, rounds: Int): Int {
    var sum = 0
    for (round in 0..<rounds) if (grid != null) sum += grid.gap + round
    return sum
}

fun main() {
    for (size in listOf(0, 1, 7, 64, 333)) {
        val grids = listOf(Grid(values(size), 9), WideGrid(values(size), 4, 1L shl 40))
        for (grid in grids) {
            println(listOf(grid.shift(50), grid.shift(50), grid.values.contentHashCode()))
            println(listOf(grid.shiftChanging(40), grid.gap, grid.shiftCalling(30), grid.gap))
            println(listOf(grid.shiftBoth(grid, 45), grid.shiftBoth(grids[0], 45), grids[0].gap))
            println(listOf(grid.visit(3, 25), grid.visits, extras(grid, size), missing(grid, size), missing(null, size)))
        }
    }
}
