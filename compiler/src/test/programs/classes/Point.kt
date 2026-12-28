package classes

class Point(val x: Int, var y: Int) {
    val sum get() = x + y
    fun moved(by: Int) = Point(x + by, y + by)
    override fun toString() = "($x, $y)"
}
