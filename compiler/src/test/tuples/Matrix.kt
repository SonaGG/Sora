package tuples

value class Matrix(
    val a: Float, val b: Float, val c: Float, val d: Float, val e: Float, val f: Float, val g: Float, val h: Float,
    val i: Float, val j: Float, val k: Float, val l: Float, val m: Float, val n: Float, val o: Float, val p: Float,
) {
    fun transposed() = Matrix(a, e, i, m, b, f, j, n, c, g, k, o, d, h, l, p)
}
