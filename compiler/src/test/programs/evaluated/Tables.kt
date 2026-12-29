package evaluated

object Tables {
    val squares = IntArray(32) { it * it }
    val bits = ByteArray(16) { (it xor (it shr 1)).toByte() }
    val halves = FloatArray(8) { it / 2f - 1f }
    val mixed = LongArray(6) { (it.toLong() shl 33) / 3 - (-7L % (it + 1)) }
    val points = Array(5) { Point(it, it % 3) }
    val names = arrayOf("a", null, "c")
    val unsigned = (4_000_000_000u / 7u).toInt() ushr 3
}
