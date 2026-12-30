package gg.sona.sora.lower

import gg.sona.sora.mir.IntPredicate
import gg.sona.sora.mir.MirBuilder
import gg.sona.sora.mir.MirOp
import gg.sona.sora.mir.MirType

internal class ListStorage(private val builder: MirBuilder, private val flow: Flow) {
    fun allocate(allocator: Int, empty: Int, size: Int): Int {
        if (builder.constantOf(size) == 0L) return builder.objectAddress(empty)
        val result = flow.join(Representation.REFERENCE)
        val isEmpty = flow.split(builder.compare(IntPredicate.EQ, size, constant(0)))
        flow.jump(result, builder.objectAddress(empty))
        flow.enterFalse(isEmpty)
        flow.jump(result, flow.call(allocator, MirType.REF, size))
        return flow.place(result)
    }

    fun grow(capacity: Int, needed: Int): Int {
        val half = builder.binary(MirOp.ASHR, capacity, constant(1))
        val isEmpty = builder.compare(IntPredicate.EQ, capacity, constant(0))
        val grown = builder.select(isEmpty, constant(INITIAL), builder.binary(MirOp.ADD, capacity, half))
        val enough = builder.select(isPositive(grown, needed), grown, needed)
        val largest = builder.select(builder.compare(IntPredicate.SGT, needed, constant(LARGEST)), constant(Int.MAX_VALUE), constant(LARGEST))
        return builder.select(builder.compare(IntPredicate.SGT, builder.binary(MirOp.SUB, enough, constant(LARGEST)), constant(0)), largest, enough)
    }

    private fun isPositive(grown: Int, needed: Int): Int =
        builder.compare(IntPredicate.SGE, builder.binary(MirOp.SUB, grown, needed), constant(0))

    private fun constant(value: Int): Int = builder.const(MirType.I32, value.toLong())

    companion object {
        private const val LIST_CONSTRUCTOR = "kotlin.collections/ArrayList.<init>"
        private const val GROWTH = "kotlin.collections/AbstractList.Companion.newCapacity"
        private const val INITIAL = 10
        private const val LARGEST = Int.MAX_VALUE - 8

        fun isBuiltBy(function: Declaration?): Boolean = function?.name == LIST_CONSTRUCTOR

        fun startsEmpty(function: Declaration?): Boolean = isBuiltBy(function) && function?.parameters?.isEmpty() == true

        fun growth(context: LoweringContext): Int = ListStorage(context.builder, context.flow).grow(context.parameter(1), context.parameter(2))

        fun replaces(function: Declaration): Boolean = function.name == GROWTH
    }
}
