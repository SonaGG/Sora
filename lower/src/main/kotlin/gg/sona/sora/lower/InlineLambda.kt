package gg.sona.sora.lower

import gg.sona.sora.klib.IrTree
import gg.sona.sora.klib.NodeKind
import gg.sona.sora.klib.Slot

internal class InlineLambda(
    private val owner: FunctionLowering,
    private val context: LoweringContext,
    private val node: Int,
    val function: Declaration,
    private val bound: List<InlineArgument>,
    private val isLent: Boolean,
) {
    val types: List<Representation> = context.program.types.ofParameters(function).drop(bound.size)
    val result: Representation = context.program.types.representation(function.scope, function[Slot.TYPE])

    fun bounds(index: Int): Bounds {
        val parameter = function.parameters[index + bound.size]
        return context.program.bounds.of(function.scope, function.tree[parameter, Slot.TYPE], function)
    }

    fun invoke(arguments: IntArray): Int {
        for (argument in bound) owner.bind(function, argument)
        arguments.forEachIndexed { index, value -> owner.locals.bind(function, function.parameters[index + bound.size], value, types[index]) }
        return owner.lowerInline(function, result)
    }

    fun returnedReference(): ReturnedReference? {
        if (function[Slot.BODY] == IrTree.NONE) return null
        val tree = context.tree
        val returned = returned(tree, context.statements(function)) ?: return null
        return ReturnedReference(owner, context, returned).takeIf { isLambda(tree, returned) }
    }

    fun materialize(lent: MutableList<Int>? = null): Local {
        val owned = lent.takeIf { isLent }
        val values = IntArray(bound.size) { index -> bound[index].let { it.lambda?.materialize()?.value ?: it.value } }
        return Local(owner.references.create(node, values, owned).also { owned?.add(it) }, isMutable = false, Representation.REFERENCE)
    }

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
