package gg.sona.sora.lower

import gg.sona.sora.klib.IrTree
import gg.sona.sora.klib.Slot

internal class TryLowering(private val context: LoweringContext, private val function: FunctionLowering) {
    private val program = context.program
    private val tree = context.tree
    private val flow = context.flow
    private val regions = context.regions

    fun lower(node: Int): Int {
        val result = flow.join(function.representation(node))
        val finalizer = tree[node, Slot.FINALLY]
        val catches = context.children(node, Slot.CATCHES)
        val outer = flow.handler
        val depth = regions.depth
        if (finalizer == IrTree.NONE) {
            lowerProtected(node, catches, result, outer, depth)
        } else {
            val onFailure = flow.join()
            regions.enter(FinallyRegion(function, finalizer, outer))
            lowerProtected(node, catches, result, onFailure, depth)
            regions.leave()
            flow.handler = outer
            rethrow(onFailure, finalizer)
        }
        flow.handler = outer
        return flow.place(result)
    }

    private fun lowerProtected(node: Int, catches: List<Int>, result: Join, handler: Join?, depth: Int) {
        val onThrow = if (catches.isEmpty()) handler else flow.join()
        flow.handler = onThrow
        finish(tree[node, Slot.VALUE], result, depth)
        flow.handler = handler
        if (onThrow == null || onThrow === handler || onThrow.edges.isEmpty()) return
        flow.place(onThrow)
        val exception = context.heap.exception()
        for (clause in catches) if (flow.isReachable) lowerCatch(clause, exception, result, depth)
        if (flow.isReachable) flow.fail(program.runtime.throwException, exception)
    }

    private fun lowerCatch(clause: Int, exception: Int, result: Join, depth: Int) {
        val parameter = tree[clause, Slot.CATCH_PARAMETER]
        val type = checkNotNull(program.types.erased(context.scope, tree[parameter, Slot.TYPE]).declaration)
        val catchesAll = type.name == THROWABLE
        val isMatch = if (catchesAll) null else flow.split(context.builder.call(program.typeTests.test(type), Representation.BOOLEAN.type, exception))
        function.bind(tree[parameter, Slot.SYMBOL], exception, Representation.REFERENCE)
        finish(tree[clause, Slot.VALUE], result, depth)
        isMatch?.let(flow::enterFalse)
    }

    private fun finish(node: Int, result: Join, depth: Int) {
        val value = function.lower(node, result.representation)
        regions.unwindTo(depth)
        flow.jump(result, value)
    }

    private fun rethrow(onFailure: Join, finalizer: Int) {
        if (onFailure.edges.isEmpty()) return
        flow.place(onFailure)
        val exception = context.heap.exception()
        function.lowerStatement(finalizer)
        if (flow.isReachable) flow.fail(program.runtime.throwException, exception)
    }

    private companion object {
        const val THROWABLE = "kotlin/Throwable"
    }
}
