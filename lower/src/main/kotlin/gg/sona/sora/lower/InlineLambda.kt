package gg.sona.sora.lower

import gg.sona.sora.klib.IrTree
import gg.sona.sora.klib.NodeKind
import gg.sona.sora.klib.Slot

internal class InlineLambda(
    private val owner: FunctionLowering,
    private val context: LoweringContext,
    private val node: Int,
    private val bound: IntArray,
) {
    val function: Declaration = context.scope.declare(context.tree, invoked(context.tree, node))
    val types: List<Representation> = context.program.types.ofParameters(function).drop(bound.size)
    val result: Representation = context.program.types.ofReturn(function)

    fun bounds(index: Int): Bounds {
        val parameter = function.parameters[index + bound.size]
        return context.program.bounds.of(function.scope, function.tree[parameter, Slot.TYPE], function)
    }

    fun invoke(arguments: IntArray): Int {
        val values = bound + arguments
        function.parameters.forEachIndexed { index, parameter ->
            val representation = context.program.types.ofParameter(function, parameter)
            owner.bind(function.tree[parameter, Slot.SYMBOL], values[index], representation)
        }
        return owner.lowerInline(function, result)
    }

    fun materialize() = Local(owner.references.create(node, bound), isMutable = false, Representation.REFERENCE)

    companion object {
        fun isLambda(tree: IrTree, node: Int): Boolean =
            tree.kind(node) == NodeKind.RICH_FUNCTION_REFERENCE || tree.kind(node) == NodeKind.RICH_PROPERTY_REFERENCE

        fun invoked(tree: IrTree, node: Int): Int =
            tree[node, if (tree.kind(node) == NodeKind.RICH_FUNCTION_REFERENCE) Slot.INVOKE_FUNCTION else Slot.GETTER_FUNCTION]
    }
}
