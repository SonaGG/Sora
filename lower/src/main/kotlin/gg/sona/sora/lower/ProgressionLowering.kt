package gg.sona.sora.lower

import gg.sona.sora.mir.FunctionFlag
import gg.sona.sora.mir.IntPredicate
import gg.sona.sora.mir.MirBuilder
import gg.sona.sora.mir.MirOp
import gg.sona.sora.mir.MirType

internal class ProgressionLowering(private val program: ProgramLowering, private val builder: MirBuilder, private val flow: Flow) {
    fun last(start: Int, end: Int, step: Int, representation: Representation): Int {
        val zero = builder.const(representation.type, 0)
        val result = flow.join(representation)
        val isForward = flow.split(builder.compare(IntPredicate.SGT, step, zero))
        val isDone = flow.split(builder.compare(IntPredicate.SGE, start, end))
        flow.jump(result, end)
        flow.enterFalse(isDone)
        flow.jump(result, builder.binary(MirOp.SUB, end, remainder(end, start, step)))
        flow.enterFalse(isForward)
        val isBackward = flow.split(builder.compare(IntPredicate.SLT, step, zero))
        val isOver = flow.split(builder.compare(IntPredicate.SLE, start, end))
        flow.jump(result, end)
        flow.enterFalse(isOver)
        flow.jump(result, builder.binary(MirOp.ADD, end, remainder(start, end, builder.binary(MirOp.SUB, zero, step))))
        flow.enterFalse(isBackward)
        flow.fail(program.throwers.withMessage("IllegalArgumentException"), builder.objectAddress(program.string("Step is zero.")))
        return flow.place(result)
    }

    private fun remainder(high: Int, low: Int, step: Int): Int = builder.binary(MirOp.UREM, builder.binary(MirOp.SUB, high, low), step)

    companion object {
        private const val FUNCTION = "kotlin.internal/getProgressionLastElement"
        private val REPRESENTATIONS = setOf(Representation.INT, Representation.LONG)

        fun flags(function: Declaration): Int = if (function.name == FUNCTION) FunctionFlag.ALWAYS_INLINE.mask else 0

        fun end(context: LoweringContext, result: Representation): Int =
            ProgressionLowering(context.program, context.builder, context.flow).last(context.parameter(0), context.parameter(1), context.parameter(2), result)

        fun replaces(function: Declaration, signature: Signature): Boolean = function.name == FUNCTION && signature.result in REPRESENTATIONS
    }
}
