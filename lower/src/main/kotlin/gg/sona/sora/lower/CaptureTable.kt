package gg.sona.sora.lower

import gg.sona.sora.klib.ChildSlots
import gg.sona.sora.klib.IrTree
import gg.sona.sora.klib.NodeKind
import gg.sona.sora.klib.Slot
import gg.sona.sora.klib.SymbolReference

internal class CaptureTable(private val types: TypeMapper, private val shared: SharedVariables) {
    private val uses = HashMap<Declaration, CaptureUses>()
    private val captures = HashMap<Declaration, List<Capture>>()

    fun of(declaration: Declaration): List<Capture> = captures.getOrPut(declaration) {
        val reachable = LinkedHashSet<Declaration>()
        val pending = ArrayDeque(listOf(declaration))
        while (pending.isNotEmpty()) {
            val next = pending.removeFirst()
            if (reachable.add(next)) pending.addAll(uses(next).callees)
        }
        val result = LinkedHashMap<Int, Representation>()
        for (callee in reachable) {
            val own = uses(callee)
            for ((symbol, representation) in own.values) if (symbol !in own.declared) result.putIfAbsent(symbol, representation)
        }
        val declared = uses(declaration).declared + enclosingReceivers(declaration) + ofOuter(declaration)
        result.filterKeys { it !in declared }.map { (symbol, representation) -> Capture(symbol, representation) }
    }

    private fun ofOuter(declaration: Declaration): List<Int> {
        val outer = declaration.takeIf { it.kind == NodeKind.CLASS && it.classFlags.isInner }?.owner ?: return emptyList()
        return of(outer).map(Capture::symbol) + ofOuter(outer)
    }

    private fun enclosingReceivers(declaration: Declaration): Set<Int> {
        if (declaration.kind != NodeKind.CLASS) return emptySet()
        val inner = generateSequence(declaration) { it.owner }.takeWhile { it.classFlags.isInner }
        return inner.mapNotNull { it.owner }.mapTo(HashSet()) { it.tree[it[Slot.THIS_RECEIVER], Slot.SYMBOL] }
    }

    private fun uses(declaration: Declaration): CaptureUses = uses.getOrPut(declaration) {
        CaptureUses().also { visit(declaration.scope, declaration.tree, declaration.node, it) }
    }

    private fun visit(scope: Scope, tree: IrTree, node: Int, uses: CaptureUses) {
        val kind = tree.kind(node)
        when (kind) {
            NodeKind.VARIABLE, NodeKind.VALUE_PARAMETER -> uses.declared.add(tree[node, Slot.SYMBOL])
            NodeKind.GET_VALUE, NodeKind.SET_VALUE -> {
                val symbol = tree[node, Slot.SYMBOL]
                if (shared.contains(scope.source, symbol)) uses.values.putIfAbsent(symbol, Representation.REFERENCE)
                else if (kind == NodeKind.GET_VALUE) uses.values.putIfAbsent(symbol, types.stored(scope, tree[node, Slot.TYPE]))
            }
            NodeKind.FUNCTION, NodeKind.CLASS -> scope.declare(tree, node)
            NodeKind.CALL, NodeKind.CONSTRUCTOR_CALL, NodeKind.DELEGATING_CONSTRUCTOR_CALL -> {
                val callee = scope[SymbolReference(tree[node, Slot.SYMBOL])]
                val target = if (kind == NodeKind.CALL) callee?.takeIf { it.owner == null } else callee?.owner
                if (target != null) uses.callees.add(target)
            }
            else -> Unit
        }
        for (slot in ChildSlots.of(kind)) tree.forEachChild(node, slot) { visit(scope, tree, it, uses) }
        Bodies.decode(scope.source, tree, node)?.let { visit(scope, tree, it, uses) }
    }
}
