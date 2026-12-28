package gg.sona.sora.interop

internal object Interleaved {
    fun of(first: Int, second: Int): Long = spread(first) or (spread(second) shl 1)

    private fun spread(value: Int): Long {
        var bits = value.toLong() and 0xFFFFFFFFL
        bits = (bits or (bits shl 16)) and 0x0000FFFF0000FFFFL
        bits = (bits or (bits shl 8)) and 0x00FF00FF00FF00FFL
        bits = (bits or (bits shl 4)) and 0x0F0F0F0F0F0F0F0FL
        bits = (bits or (bits shl 2)) and 0x3333333333333333L
        return (bits or (bits shl 1)) and 0x5555555555555555L
    }
}
