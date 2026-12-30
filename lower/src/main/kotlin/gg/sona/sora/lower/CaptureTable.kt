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
        val result = free(reachable(declaration)).getValue(declaration)
        val declared = uses(declaration).declared + enclosingReceivers(declaration) + ofOuter(declaration)
        result.filterKeys { it !in declared }.map { (symbol, representation) -> Capture(symbol, representation) }
    }

    fun ofCallable(function: Declaration): List<Capture> = when {
        !function.isLocal -> emptyList()
        function.kind == NodeKind.CONSTRUCTOR -> of(checkNotNull(function.owner))
        function.owner == null -> of(function)
        else -> emptyList()
    }

    private fun reachable(declaration: Declaration): Set<Declaration> {
        val reachable = LinkedHashSet<Declaration>()
        val pending = ArrayDeque(listOf(declaration))
        while (pending.isNotEmpty()) {
            val next = pending.removeFirst()
            if (reachable.add(next)) pending.addAll(uses(next).callees)
        }
        return reachable
    }

    private fun free(declarations: Set<Declaration>): Map<Declaration, Map<Int, Representation>> {
        val free = declarations.associateWith { declaration ->
            val own = uses(declaration)
            LinkedHashMap(own.values.filterKeys { it !in own.declared })
        }
        do {
            var hasChanged = false
            for (declaration in declarations.reversed()) {
                val own = uses(declaration)
                val known = free.getValue(declaration)
                for (callee in own.callees) {
                    if (callee === declaration) continue
                    for ((symbol, representation) in free.getValue(callee)) {
                        if (symbol !in own.declared && known.putIfAbsent(symbol, representation) == null) hasChanged = true
                    }
                }
            }
        } while (hasChanged)
        return free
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
