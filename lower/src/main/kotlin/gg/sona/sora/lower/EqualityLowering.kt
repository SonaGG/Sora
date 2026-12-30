package gg.sona.sora.lower

import gg.sona.sora.mir.FloatPredicate
import gg.sona.sora.mir.IntPredicate
import gg.sona.sora.mir.MirOp
import gg.sona.sora.mir.MirType

internal class EqualityLowering(context: LoweringContext) {
    private val program = context.program
    private val builder = context.builder
    private val flow = context.flow
    private val tuples = context.heap.tuples
    private val coercion = Coercion(context)

    fun compare(left: Int, right: Int, representation: Representation): Int = when {
        representation.isTuple -> compareTuples(left, right, representation)
        representation.isFloating -> compareTotally(left, right, representation)
        representation.isPrimitive -> builder.compare(IntPredicate.EQ, left, right)
        else -> compareStructurally(left, right)
    }

    private fun compareTuples(left: Int, right: Int, representation: Representation): Int {
        val type = checkNotNull(representation.valueClass)
        if (!program.types.comparesByValue(type)) {
            val (first, second) = listOf(left, right).map { coercion.coerce(it, representation, Representation.REFERENCE) }
            return compareStructurally(first, second)
        }
        val result = flow.join(Representation.BOOLEAN)
        var index = 0
        for (part in componentsOf(type)) {
            val (first, second) = listOf(left, right).map { tuples.slice(it, index, part) }
            val isEqual = flow.split(compare(first, second, if (part.isReference) Representation.REFERENCE else part))
            val next = flow.join()
            flow.jump(next)
            flow.enterFalse(isEqual)
            flow.jump(result, builder.const(MirType.I1, 0))
            flow.place(next)
            index += part.leaves.size
        }
        flow.jump(result, builder.const(MirType.I1, 1))
        return flow.place(result)
    }

    private fun componentsOf(type: Declaration): List<Representation> =
        program.types.tuples.componentsOf(type)?.map { it.representation } ?: listOf(program.types.ofField(type.fields.single()))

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
