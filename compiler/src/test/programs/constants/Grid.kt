package constants

class Grid(size: Int, val cell: Int) {
    val columns = (size + cell - 1) / cell
    val isWide = columns > 10
    val scale = 1f / cell

    fun index(position: Int) = position / cell * columns + position % columns
}
