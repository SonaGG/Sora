package gg.sona.sora.lower.flattening

import gg.sona.sora.lower.Representation
import gg.sona.sora.mir.MirBuilder
import gg.sona.sora.mir.MirOp
import gg.sona.sora.mir.MirType

internal class FlatWord(private val builder: MirBuilder, private val leaves: List<Representation>) {
    private val starts = leaves.runningFold(0) { start, leaf -> start + leaf.size * Byte.SIZE_BITS }

    fun join(values: IntArray): Int = values.indices.map { index -> shifted(MirOp.SHL, widened(values[index], leaves[index]), starts[index]) }
        .reduce { left, right -> builder.binary(MirOp.OR, left, right) }

    fun split(word: Int): IntArray = IntArray(leaves.size) { index -> narrowed(shifted(MirOp.LSHR, word, starts[index]), leaves[index]) }

    private fun shifted(op: MirOp, word: Int, distance: Int): Int =
        if (distance == 0) word else builder.binary(op, word, builder.const(MirType.I64, distance.toLong()))

    private fun widened(value: Int, leaf: Representation): Int =
        builder.convert(MirOp.ZEXT, if (leaf.isFloating) builder.convert(MirOp.BITCAST, value, MirType.I32) else value, MirType.I64)

    private fun narrowed(word: Int, leaf: Representation): Int {
        val bits = builder.convert(MirOp.TRUNC, word, if (leaf.isFloating) MirType.I32 else leaf.type)
        return if (leaf.isFloating) builder.convert(MirOp.BITCAST, bits, leaf.type) else bits
    }
}
