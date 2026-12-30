package gg.sona.sora.lower.manual

import gg.sona.sora.klib.Slot
import gg.sona.sora.lower.AliasGroup
import gg.sona.sora.lower.Declaration
import gg.sona.sora.lower.Flow
import gg.sona.sora.lower.FunctionLowering
import gg.sona.sora.lower.LoweringContext
import gg.sona.sora.lower.Representation
import gg.sona.sora.mir.MirType

internal class ManualLowering(private val context: LoweringContext, private val function: FunctionLowering) {
    private val program = context.program
    private val runtime = program.runtime

    fun lower(node: Int, callee: Declaration): Int? = when (callee.name) {
        ManualNames.HAS_COLLECTOR -> context.builder.const(MirType.I1, if (program.collects) 1 else 0)
        ManualNames.OWNING -> {
            context.isOwning = !program.collects
            function.lower(context.tree[node, Slot.ARGUMENTS], Representation.REFERENCE).also { context.isOwning = false }
        }
        ManualNames.RECLAIM -> withArguments(node, REFERENCES) { if (!program.collects) context.builder.call(runtime.reclaim, MirType.VOID, *it) }
        ManualNames.READ_REFERENCE -> if (program.collects) null else readReference(node)
        ManualNames.WRITE_REFERENCE -> if (program.collects) null else withArguments(node, WRITTEN) { context.heap.initialize(place(it), Representation.REFERENCE, it[2], AliasGroup.NATIVE) }
        else -> if (program.collects) null else FUNCTIONS[callee.name]?.let { external(node, it) }
    }

    private fun readReference(node: Int): Int {
        var result = Flow.NONE
        withArguments(node, PLACE) { result = context.heap.load(place(it), Representation.REFERENCE, AliasGroup.NATIVE) }
        return result
    }

    private fun place(values: IntArray): Int = context.builder.let { it.index(it.toPointer(values[0]), values[1], Int.SIZE_BYTES) }

    private fun external(node: Int, function: ManualFunction): Int {
        val signature = function.signature
        var result = Flow.NONE
        withArguments(node, signature.parameters) { result = context.flow.call(program.external(function.symbol, signature), signature.result.type, *it) }
        return if (signature.result.isValue) result else Flow.NONE
    }

    private inline fun withArguments(node: Int, types: List<Representation>, action: (IntArray) -> Unit): Int {
        val nodes = context.children(node, Slot.ARGUMENTS)
        val values = IntArray(nodes.size) { index -> function.lower(nodes[index], types[index]).also { if (!context.flow.isReachable) return Flow.NONE } }
        action(values)
        return Flow.NONE
    }

    private companion object {
        val PLACE = listOf(Representation.LONG, Representation.INT)
        val WRITTEN = PLACE + Representation.REFERENCE
        val REFERENCES = listOf(Representation.REFERENCE)
        val FUNCTIONS = ManualFunction.entries.associateBy { "gg.sona.sora/${it.description}" }
    }
}
