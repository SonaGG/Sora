package gg.sona.sora.lower

import gg.sona.sora.mir.FloatPredicate
import gg.sona.sora.mir.IntPredicate
import gg.sona.sora.mir.MirOp
import gg.sona.sora.mir.MirType

internal class EqualityLowering(context: LoweringContext) {
    private val program = context.program
    private val builder = context.builder
    private val flow = context.flow

    fun compare(left: Int, right: Int, representation: Representation): Int = when {
        representation.isFloating -> compareTotally(left, right, representation)
        representation.isPrimitive -> builder.compare(IntPredicate.EQ, left, right)
        else -> compareStructurally(left, right)
    }

    private fun compareTotally(left: Int, right: Int, operand: Representation): Int {
        val bits = if (operand.kind == ValueKind.DOUBLE) MirType.I64 else MirType.I32
        val leftBits = builder.convert(MirOp.BITCAST, left, bits)
        val isSame = builder.compare(IntPredicate.EQ, leftBits, builder.convert(MirOp.BITCAST, right, bits))
        val isUnordered = builder.binary(MirOp.AND, builder.compare(FloatPredicate.UNE, left, left), builder.compare(FloatPredicate.UNE, right, right))
        return builder.binary(MirOp.OR, isSame, isUnordered)
    }

    private fun compareStructurally(left: Int, right: Int): Int {
        val result = flow.join(Representation.BOOLEAN)
        val isNull = flow.split(builder.compare(IntPredicate.EQ, left, builder.nullRef()))
        flow.jump(result, builder.compare(IntPredicate.EQ, right, builder.nullRef()))
        flow.enterFalse(isNull)
        flow.jump(result, flow.call(program.dispatch.selector(program.known.equals).index, MirType.I1, left, right))
        return flow.place(result)
    }
}
