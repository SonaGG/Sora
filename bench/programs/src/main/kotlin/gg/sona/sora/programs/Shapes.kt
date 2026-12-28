package gg.sona.sora.programs

internal fun shapes(): Long {
    val items = List(1000) { index ->
        val size = index.toLong()
        when (index * 7 % 3) {
            0 -> Square(size)
            1 -> Rectangle(size, size + 1)
            else -> Triangle(size, size + 2)
        }
    }
    var sum = 0L
    repeat(10_000) { round -> for (item in items) sum += item.area() xor round.toLong() }
    return sum
}
