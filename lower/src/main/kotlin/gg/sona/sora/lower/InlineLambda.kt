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
            owner.locals.bind(function, parameter, values[index], representation)
        }
        return owner.lowerInline(function, result)
    }

    fun returnedReference(): ReturnedReference? {
        if (function[Slot.BODY] == IrTree.NONE) return null
        val tree = context.tree
        val returned = returned(tree, context.statements(function)) ?: return null
        return ReturnedReference(owner, context, returned).takeIf { isLambda(tree, returned) }
    }

    fun materialize() = Local(owner.references.create(node, bound), isMutable = false, Representation.REFERENCE)

    companion object {
        private val WRAPPERS = setOf(NodeKind.BLOCK_BODY, NodeKind.RETURNABLE_BLOCK, NodeKind.INLINED_FUNCTION_BLOCK)

        fun returned(tree: IrTree, node: Int): Int? = when (tree.kind(node)) {
            in WRAPPERS -> tree[node, Slot.STATEMENTS].takeIf { it != IrTree.NONE && tree.next(it) == IrTree.NONE }?.let { returned(tree, it) }
            NodeKind.RETURN -> returned(tree, tree[node, Slot.VALUE])
            else -> node
        }

        fun isLambda(tree: IrTree, node: Int): Boolean =
            tree.kind(node) == NodeKind.RICH_FUNCTION_REFERENCE || tree.kind(node) == NodeKind.RICH_PROPERTY_REFERENCE

        fun invoked(tree: IrTree, node: Int): Int =
            tree[node, if (tree.kind(node) == NodeKind.RICH_FUNCTION_REFERENCE) Slot.INVOKE_FUNCTION else Slot.GETTER_FUNCTION]
    }
}
