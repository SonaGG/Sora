package gg.sona.sora.lower

import gg.sona.sora.klib.IrTree
import gg.sona.sora.klib.NodeKind
import gg.sona.sora.klib.Slot

internal class WorkerLowering(private val context: LoweringContext, private val function: FunctionLowering, private val calls: CallLowering) {
    private val program = context.program
    private val tree = context.tree

    fun execute(node: Int): Int {
        val target = program.resolver.topLevelFunction("kotlin.native.concurrent", EXECUTE)
        val signature = program.signature(target)
        val nodes = context.children(node, Slot.ARGUMENTS)
        val arguments = IntArray(nodes.size)
        for (index in 0..<nodes.lastIndex) {
            arguments[index] = function.lower(nodes[index], signature.parameters[index])
            if (!context.flow.isReachable) return Flow.NONE
        }
        arguments[nodes.lastIndex] = context.builder.functionAddress(job(nodes.last()))
        return calls.invoke(program.function(target), signature, arguments)
    }

    private fun job(reference: Int): Int {
        if (tree.kind(reference) != NodeKind.RICH_FUNCTION_REFERENCE || tree[reference, Slot.ARGUMENTS] != IrTree.NONE) {
            throw UnsupportedFeatureException("Worker job that is not a plain function")
        }
        return program.bridge(context.scope.declare(tree, tree[reference, Slot.INVOKE_FUNCTION]), JOB)
    }

    companion object {
        const val INTRINSIC = "WORKER_EXECUTE"
        private const val EXECUTE = "executeImpl(kotlin.native.concurrent.Worker;kotlin.native.concurrent.TransferMode;" +
            "kotlin.Function0<kotlin.Any?>;kotlinx.cinterop.CPointer<kotlinx.cinterop.CFunction<*>>){}"
        private val JOB = Signature(listOf(Representation.REFERENCE), Representation.REFERENCE)
    }
}
