package gg.sona.sora.lower

internal class BitUnit(val offset: Long, val size: Long, val shift: Int) {
    val alignment: Int get() = size.toInt()

    companion object {
        private val SIZES = longArrayOf(1, 2, 4, 8)

        fun of(member: ForeignMember): BitUnit? {
            for (size in SIZES) {
                val bits = size * Byte.SIZE_BITS
                val shift = member.offset % bits
                if (shift + member.bitCount <= bits) return BitUnit(member.offset / bits * size, size, shift.toInt())
            }
            return null
        }
    }
}
