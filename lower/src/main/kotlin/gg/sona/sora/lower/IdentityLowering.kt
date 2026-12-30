package gg.sona.sora.lower

import gg.sona.sora.mir.IntPredicate
import gg.sona.sora.mir.MirOp
import gg.sona.sora.mir.MirType

internal class IdentityLowering(
    private val context: LoweringContext,
    private val function: FunctionLowering,
    private val calls: CallLowering,
    private val members: MemberLowering,
) {
    private val program = context.program
    private val builder = context.builder
    private val flow = context.flow
    private val equality = EqualityLowering(context)

    fun lower(closure: Closure, member: Declaration) {
        flow.start()
        if (member === program.known.equals) equals(closure) else function.returnValue(hashCode(closure))
    }

    fun lowerConstant(value: Int) {
        flow.start()
        function.returnValue(builder.objectAddress(value))
    }

    private fun equals(closure: Closure) {
        val other = context.parameter(1)
        val result = flow.join(Representation.BOOLEAN)
        val isNull = flow.split(builder.compare(IntPredicate.EQ, other, builder.nullRef()))
        flow.jump(result, builder.const(MirType.I1, 0))
        flow.enterFalse(isNull)
        requireTrue(builder.call(program.typeTests.test(closure), MirType.I1, other), result)
        for (slot in compared(closure)) {
            requireTrue(equality.compare(members.load(context.parameter(0), slot), members.load(other, slot.untracked), slot.representation), result)
        }
        flow.jump(result, builder.const(MirType.I1, 1))
        function.returnValue(flow.place(result))
    }

    private fun requireTrue(condition: Int, result: Join) {
        val next = flow.join()
        val isTrue = flow.split(condition)
        flow.jump(next)
        flow.enterFalse(isTrue)
        flow.jump(result, builder.const(MirType.I1, 0))
        flow.place(next)
    }

    private fun hashCode(closure: Closure): Int {
        val seed = builder.const(MirType.I32, checkNotNull(closure.reflection).hash.toLong())
        return compared(closure).fold(seed) { sum, slot ->
            val scaled = builder.binary(MirOp.MUL, sum, builder.const(MirType.I32, Reflection.HASH_FACTOR.toLong()))
            builder.binary(MirOp.ADD, scaled, hash(slot))
        }
    }

    private fun hash(slot: FieldSlot): Int {
        val value = members.load(context.parameter(0), slot)
        val representation = slot.representation
        if (!representation.isPrimitive) return hashOfReference(function.coerce(value, representation, Representation.REFERENCE))
        val callee = program.known.hashCode(representation)
        return calls.invoke(program.function(callee), program.signature(callee), intArrayOf(value))
    }

    private fun hashOfReference(value: Int): Int {
        val result = flow.join(Representation.INT)
        val isNull = flow.split(builder.compare(IntPredicate.EQ, value, builder.nullRef()))
        flow.jump(result, builder.const(MirType.I32, 0))
        flow.enterFalse(isNull)
        flow.jump(result, flow.call(program.dispatch.selector(program.known.hashCode).index, MirType.I32, value))
        return flow.place(result)
    }

    private fun compared(closure: Closure): List<FieldSlot> = closure.keys.take(checkNotNull(closure.reflection).comparedCount).map(closure.shape::slot)
}
