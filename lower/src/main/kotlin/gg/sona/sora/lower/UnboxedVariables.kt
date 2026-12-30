package gg.sona.sora.lower

import gg.sona.sora.klib.ChildSlots
import gg.sona.sora.klib.IrTree
import gg.sona.sora.klib.NodeKind
import gg.sona.sora.klib.Slot
import gg.sona.sora.klib.TypeOperator
import gg.sona.sora.klib.VariableFlags

internal class UnboxedVariables(private val context: LoweringContext) {
    private val tree = context.tree
    private val representations = HashMap<Int, Representation>()
    private val visited = HashSet<Int>()
    private val sources = LinkedHashMap<Int, MutableList<Int>>()
    private val results = HashMap<Int, MutableList<Int>>()
    private val writes = HashMap<Int, MutableList<Int>>()
    private val lambdas = ArrayList<Int>()

    fun find(owner: Int, body: Int) {
        if (!visited.add(owner)) return
        visit(body, isInlined = false)
        if (sources.isNotEmpty()) {
            while (lambdas.isNotEmpty()) visitLambda(lambdas.removeLast())
            solve()
        }
        listOf(sources, results, writes).forEach { it.clear() }
        lambdas.clear()
    }

    fun of(symbol: Int): Representation? = if (representations.isEmpty()) null else representations[symbol]?.takeUnless { it.isReference }

    fun ofResult(node: Int): Representation? =
        if (representations.isEmpty() || tree.kind(node) !in FORWARDING || !own(node).isReference) null else evaluate(node)?.takeUnless { it.isReference }

    private fun visitLambda(function: Int) {
        if (!visited.add(tree[function, Slot.BODY])) return
        visit(Bodies.decode(context.source, tree, function) ?: return, isInlined = false)
    }

    private fun visit(node: Int, isInlined: Boolean) {
        val kind = tree.kind(node)
        when (kind) {
            NodeKind.CLASS, NodeKind.FUNCTION -> return
            NodeKind.VARIABLE -> if (isInlined) declare(node)
            NodeKind.SET_VALUE -> writes.getOrPut(tree[node, Slot.SYMBOL], ::ArrayList).add(tree[node, Slot.VALUE])
            NodeKind.RETURN -> results.getOrPut(tree[node, Slot.SYMBOL], ::ArrayList).add(tree[node, Slot.VALUE])
            NodeKind.RETURNABLE_BLOCK -> context.children(node, Slot.STATEMENTS).lastOrNull()?.let { results.getOrPut(tree[node, Slot.SYMBOL], ::ArrayList).add(it) }
            NodeKind.CALL -> if (context.source.name(context.symbol(node)) == IDENTITY) tree.forEachChild(node, Slot.ARGUMENTS, ::keepBoxed)
            NodeKind.RICH_FUNCTION_REFERENCE -> lambdas.add(tree[node, Slot.INVOKE_FUNCTION])
            else -> Unit
        }
        val isWithin = isInlined || kind == NodeKind.INLINED_FUNCTION_BLOCK || kind == NodeKind.BLOCK && passesArguments(node)
        for (slot in ChildSlots.of(kind)) tree.forEachChild(node, slot) { visit(it, isWithin) }
    }

    private fun keepBoxed(argument: Int) {
        when (tree.kind(argument)) {
            NodeKind.TYPE_OPERATOR -> keepBoxed(tree[argument, Slot.VALUE])
            NodeKind.GET_VALUE -> representations[tree[argument, Slot.SYMBOL]] = Representation.REFERENCE
            else -> Unit
        }
    }

    private fun passesArguments(block: Int): Boolean =
        context.children(block, Slot.STATEMENTS).lastOrNull()?.let { tree.kind(it) == NodeKind.RETURNABLE_BLOCK || tree.kind(it) == NodeKind.INLINED_FUNCTION_BLOCK } == true

    private fun declare(node: Int) {
        if (VariableFlags(tree[node, Slot.FLAGS]).isLateinit || !own(node).isReference) return
        val initial = tree[node, Slot.INITIAL_VALUE]
        sources[tree[node, Slot.SYMBOL]] = if (initial == IrTree.NONE) ArrayList() else arrayListOf(initial)
    }

    private fun solve() {
        for ((symbol, values) in sources) values += writes[symbol].orEmpty()
        val targets = sources + results
        do {
            var isChanged = false
            for ((symbol, values) in targets) {
                val known = representations[symbol]
                if (known == Representation.REFERENCE) continue
                val found = values.fold(known) { joined, value -> join(joined, evaluate(value)) } ?: continue
                if (found == known) continue
                representations[symbol] = found
                isChanged = true
            }
        } while (isChanged)
    }

    private fun evaluate(node: Int): Representation? {
        val own = own(node)
        return when {
            own == Representation.NOTHING -> null
            !own.isReference -> if (own.isValue && !own.isNullable) own else Representation.REFERENCE
            else -> forwarded(node)
        }
    }

    private fun forwarded(node: Int): Representation? = when (tree.kind(node)) {
        NodeKind.GET_VALUE -> stateOf(tree[node, Slot.SYMBOL], isKnown = tree[node, Slot.SYMBOL] in sources)
        NodeKind.RETURNABLE_BLOCK -> stateOf(tree[node, Slot.SYMBOL], isKnown = tree[node, Slot.SYMBOL] in results)
        NodeKind.BLOCK, NodeKind.COMPOSITE, NodeKind.INLINED_FUNCTION_BLOCK -> {
            val last = context.children(node, Slot.STATEMENTS).lastOrNull()
            if (last == null || tree.kind(last) == NodeKind.VARIABLE) Representation.REFERENCE else evaluate(last)
        }
        NodeKind.WHEN -> context.children(node, Slot.BRANCHES).map { evaluate(tree[it, Slot.VALUE]) }.reduceOrNull(::join)
        NodeKind.TYPE_OPERATOR -> if (tree[node, Slot.OPERATOR] == TypeOperator.IMPLICIT_CAST.ordinal) evaluate(tree[node, Slot.VALUE]) else Representation.REFERENCE
        else -> Representation.REFERENCE
    }

    private fun stateOf(symbol: Int, isKnown: Boolean): Representation? = representations[symbol] ?: if (isKnown) null else Representation.REFERENCE

    private fun join(left: Representation?, right: Representation?): Representation? = when {
        left == null || left == right -> right
        right == null -> left
        else -> Representation.REFERENCE
    }

    private fun own(node: Int): Representation = context.program.types.representation(context.scope, tree[node, Slot.TYPE])

    private companion object {
        const val IDENTITY = "kotlin.internal.ir/EQEQEQ"
        val FORWARDING = setOf(
            NodeKind.GET_VALUE, NodeKind.RETURNABLE_BLOCK, NodeKind.BLOCK, NodeKind.COMPOSITE,
            NodeKind.INLINED_FUNCTION_BLOCK, NodeKind.WHEN, NodeKind.TYPE_OPERATOR,
        )
    }
}
