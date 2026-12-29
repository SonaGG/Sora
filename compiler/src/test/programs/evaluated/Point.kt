package evaluated

class Point(val x: Int, val y: Int) {
    var next: Point? = null

    companion object {
        val ORIGIN = Point(0, 0)
        val LINKED = Point(1, 2).also { it.next = ORIGIN }
    }
}
