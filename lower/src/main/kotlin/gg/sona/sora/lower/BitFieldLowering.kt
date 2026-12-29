package gg.sona.sora.lower

import gg.sona.sora.klib.Slot
import gg.sona.sora.mir.MirBuilder
import gg.sona.sora.mir.MirOp
import gg.sona.sora.mir.MirType

internal class BitFieldLowering(private val context: LoweringContext, private val function: FunctionLowering) {
    private val builder = context.builder

    fun read(node: Int): Int {
        val nodes = context.children(node, Slot.ARGUMENTS)
        val pointer = pointer(nodes) ?: return Flow.NONE
        val offset = constant(nodes[1])
        val size = constant(nodes[2]).toInt()
        val isSigned = constant(nodes[3]) != 0L
        val unused = long((Long.SIZE_BITS - size).toLong())
        val value = pieces(offset, size)
            .map { piece -> builder.shift(load(pointer, piece), piece.position) }
            .reduce { left, right -> builder.binary(MirOp.OR, left, right) }
        return builder.binary(if (isSigned) MirOp.ASHR else MirOp.LSHR, builder.binary(MirOp.SHL, value, unused), unused)
    }

    fun write(node: Int): Int {
        val nodes = context.children(node, Slot.ARGUMENTS)
        val pointer = pointer(nodes) ?: return Flow.NONE
        val value = function.lower(nodes[3], Representation.LONG)
        if (!context.flow.isReachable) return Flow.NONE
        val size = constant(nodes[2]).toInt()
        for (piece in pieces(constant(nodes[1]), size)) {
            val mask = piece.mask(size)
            val kept = builder.binary(MirOp.AND, load(pointer, piece), long(mask.inv()))
            val written = builder.binary(MirOp.AND, builder.shift(value, -piece.position), long(mask))
            val bits = builder.binary(MirOp.OR, kept, written)
            val stored = if (piece.type == MirType.I64) bits else builder.convert(MirOp.TRUNC, bits, piece.type)
            builder.store(builder.index(pointer, long(piece.start), 1), stored, 1)
        }
        return Flow.NONE
    }

    private fun pointer(nodes: List<Int>): Int? =
        function.lower(nodes[0], function.representation(nodes[0])).takeIf { context.flow.isReachable }

    private fun load(pointer: Int, piece: BitFieldPiece): Int {
        val value = builder.load(piece.type, builder.index(pointer, long(piece.start), 1), 1)
        return if (piece.type == MirType.I64) value else builder.convert(MirOp.ZEXT, value, MirType.I64)
    }

    private fun MirBuilder.shift(value: Int, distance: Int): Int = when {
        distance == 0 -> value
        distance > 0 -> binary(MirOp.SHL, value, long(distance.toLong()))
        else -> binary(MirOp.LSHR, value, long(-distance.toLong()))
    }

    private fun pieces(offset: Long, size: Int): List<BitFieldPiece> = buildList {
        if (size !in 1..Long.SIZE_BITS) throw UnsupportedFeatureException("Bit field of $size bits")
        val end = Math.floorDiv(offset + size - 1, Byte.SIZE_BITS) + 1
        var start = Math.floorDiv(offset, Byte.SIZE_BITS)
        while (start < end) {
            val bytes = (end - start).coerceAtMost(Long.SIZE_BYTES.toLong()).takeHighestOneBit()
            add(BitFieldPiece(start, (start * Byte.SIZE_BITS - offset).toInt(), ForeignType.register(bytes)))
            start += bytes
        }
    }

    private fun constant(node: Int): Long =
        ConstantValue.of(context.source, context.tree, node)?.bits ?: throw UnsupportedFeatureException("Bit field that is not constant")

    private fun long(value: Long): Int = builder.const(MirType.I64, value)
}
