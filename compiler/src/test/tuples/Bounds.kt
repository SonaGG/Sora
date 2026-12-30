package tuples

value class Bounds(val left: Int, val top: Int, val right: Int, val bottom: Int) {
    init {
        require(left <= right) { "left $left right $right" }
    }

    fun union(other: Bounds) = Bounds(minOf(left, other.left), minOf(top, other.top), maxOf(right, other.right), maxOf(bottom, other.bottom))
}
