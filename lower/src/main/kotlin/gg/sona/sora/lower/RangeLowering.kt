package gg.sona.sora.lower

import gg.sona.sora.klib.NodeKind
import gg.sona.sora.klib.Slot
import gg.sona.sora.mir.MirOp

internal class RangeLowering(private val context: LoweringContext, private val function: FunctionLowering) {
    private val tree = context.tree
    private val flow = context.flow
    private val builder = context.builder

    fun contains(name: String, node: Int): Int? {
        val element = ELEMENTS[name] ?: return null
        val (range, value) = context.children(node, Slot.ARGUMENTS)
        if (tree.kind(range) != NodeKind.CALL || function.representation(value) != element) return null
        val end = ENDS[context.source.name(context.symbol(range))] ?: return null
        val limits = context.children(range, Slot.ARGUMENTS)
        if (limits.size != 2 || limits.any { function.representation(it) != element }) return null
        val operands = IntArray(3) { index ->
            function.lower(limits.getOrElse(index) { value }, element).also { if (!flow.isReachable) return Flow.NONE }
        }
        val isUnsigned = element == Representation.CHAR
        val isAfterStart = builder.compare(CountingOrder.THROUGH.entry(isUnsigned), operands[0], operands[2])
        return builder.binary(MirOp.AND, isAfterStart, builder.compare(end.entry(isUnsigned), operands[2], operands[1]))
    }

    private companion object {
        val ELEMENTS = mapOf("Int" to Representation.INT, "Long" to Representation.LONG, "Char" to Representation.CHAR)
            .mapKeys { "kotlin.ranges/${it.key}Range.contains" }
        val ENDS = mapOf("kotlin.ranges/until" to CountingOrder.UNTIL) + listOf("Int", "Long", "Char").flatMap {
            listOf("kotlin/$it.rangeTo" to CountingOrder.THROUGH, "kotlin/$it.rangeUntil" to CountingOrder.UNTIL)
        }
    }
}
