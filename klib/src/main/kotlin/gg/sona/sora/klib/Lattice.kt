package gg.sona.sora.klib

internal object Lattice {
    fun first(code: Long): Int = gather(code)

    fun second(code: Long): Int = gather(code ushr 1)

    fun zigZag(value: Int): Int = (value ushr 1) xor -(value and 1)

    private fun gather(code: Long): Int {
        var bits = code and 0x5555555555555555L
        bits = (bits or (bits ushr 1)) and 0x3333333333333333L
        bits = (bits or (bits ushr 2)) and 0x0F0F0F0F0F0F0F0FL
        bits = (bits or (bits ushr 4)) and 0x00FF00FF00FF00FFL
        bits = (bits or (bits ushr 8)) and 0x0000FFFF0000FFFFL
        return (bits or (bits ushr 16)).toInt()
    }
}
