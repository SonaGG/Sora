package gg.sona.sora.lower

import gg.sona.sora.mir.MirType

internal class BitFieldPiece(val start: Long, val position: Int, val type: MirType) {
    fun mask(size: Int): Long {
        val field = -1L ushr (Long.SIZE_BITS - size)
        return if (position > 0) field ushr position else field shl -position
    }
}
