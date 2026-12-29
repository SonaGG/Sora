package gg.sona.sora.lower

import gg.sona.sora.mir.IntPredicate
import gg.sona.sora.mir.MirOp
import gg.sona.sora.mir.MirType

internal object ConstantFolder {
    fun normalize(type: MirType, bits: Long): Long = when (type) {
        MirType.I1 -> bits and 1
        MirType.I8 -> bits.toByte().toLong()
        MirType.I16 -> bits.toShort().toLong()
        MirType.I32, MirType.F32 -> bits.toInt().toLong()
        else -> bits
    }

    fun binary(op: MirOp, type: MirType, left: Long, right: Long): Long? {
        val result = when (type) {
            MirType.F32 -> real(op, Float.fromBits(left.toInt()), Float.fromBits(right.toInt()))?.toRawBits()?.toLong()
            MirType.F64 -> real(op, Double.fromBits(left), Double.fromBits(right))?.toRawBits()
            else -> whole(op, left, right)
        }
        return result?.let { normalize(type, it) }
    }

    fun convert(op: MirOp, from: MirType, to: MirType, value: Long): Long? {
        val result = when (op) {
            MirOp.TRUNC, MirOp.SEXT -> if (from == MirType.I1) -value else value
            MirOp.ZEXT -> value and mask(from)
            MirOp.SITOFP -> if (to == MirType.F32) value.toFloat().toRawBits().toLong() else value.toDouble().toRawBits()
            MirOp.FPEXT -> Float.fromBits(value.toInt()).toDouble().toRawBits()
            MirOp.FPTRUNC -> Double.fromBits(value).toFloat().toRawBits().toLong()
            MirOp.BITCAST -> value
            else -> return null
        }
        return normalize(to, result)
    }

    fun compare(predicate: IntPredicate, left: Long, right: Long): Boolean = when (predicate) {
        IntPredicate.EQ -> left == right
        IntPredicate.NE -> left != right
        IntPredicate.SLT -> left < right
        IntPredicate.SLE -> left <= right
        IntPredicate.SGT -> left > right
        IntPredicate.SGE -> left >= right
        IntPredicate.ULT -> left.toULong() < right.toULong()
        IntPredicate.ULE -> left.toULong() <= right.toULong()
        IntPredicate.UGT -> left.toULong() > right.toULong()
        IntPredicate.UGE -> left.toULong() >= right.toULong()
    }

    private fun whole(op: MirOp, left: Long, right: Long): Long? = when (op) {
        MirOp.ADD -> left + right
        MirOp.SUB -> left - right
        MirOp.MUL -> left * right
        MirOp.AND -> left and right
        MirOp.OR -> left or right
        MirOp.XOR -> left xor right
        MirOp.SDIV -> if (right == 0L) null else left / right
        MirOp.SREM -> if (right == 0L) null else left % right
        else -> null
    }

    private fun real(op: MirOp, left: Float, right: Float): Float? = when (op) {
        MirOp.FADD -> left + right
        MirOp.FSUB -> left - right
        MirOp.FMUL -> left * right
        MirOp.FDIV -> left / right
        else -> null
    }

    private fun real(op: MirOp, left: Double, right: Double): Double? = when (op) {
        MirOp.FADD -> left + right
        MirOp.FSUB -> left - right
        MirOp.FMUL -> left * right
        MirOp.FDIV -> left / right
        else -> null
    }

    private fun mask(type: MirType): Long = when (type) {
        MirType.I1 -> 1
        MirType.I8 -> 0xFF
        MirType.I16 -> 0xFFFF
        MirType.I32 -> 0xFFFF_FFFF
        else -> -1
    }
}
