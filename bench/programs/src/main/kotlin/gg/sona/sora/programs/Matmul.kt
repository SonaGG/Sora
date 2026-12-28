package gg.sona.sora.programs

internal fun matmul(): Long {
    val size = 300
    val left = DoubleArray(size * size) { (it % 7).toDouble() }
    val right = DoubleArray(size * size) { (it % 5).toDouble() }
    val result = DoubleArray(size * size)
    for (row in 0 until size) {
        for (inner in 0 until size) {
            val factor = left[row * size + inner]
            for (column in 0 until size) result[row * size + column] += factor * right[inner * size + column]
        }
    }
    var sum = 0.0
    for (value in result) sum += value
    return sum.toRawBits()
}
