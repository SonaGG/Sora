package gg.sona.sora.lower

import gg.sona.sora.klib.ChildSlots
import gg.sona.sora.klib.IrDecoder
import gg.sona.sora.klib.IrTree
import gg.sona.sora.klib.NodeKind
import gg.sona.sora.klib.Slot
import gg.sona.sora.klib.SymbolReference

internal class EscapingDeclarations(private val resolver: Resolver) {
    private val visited = HashSet<Declaration>()

    fun scopeOf(scope: Scope, symbol: SymbolReference): Scope? {
        val container = container(scope, symbol) ?: return null
        if (container.isReified) {
            throw UnsupportedFeatureException("Local class of ${container.name} used outside of it")
        }
        if (visited.add(container)) visit(container.scope, container.tree, container.node, isMember = true)
        else if (container.scope === scope) return null
        return container.scope
    }

    private fun container(scope: Scope, symbol: SymbolReference): Declaration? {
        val tree = IrTree(64)
        var signature = symbol.signature
        while (true) {
            val node = scope.source.file.signature(signature, IrDecoder(tree))
            if (tree.kind(node) != NodeKind.FILE_LOCAL_SIGNATURE) return null
            signature = tree[node, Slot.CONTAINER]
            LocalContainers.KINDS.firstNotNullOfOrNull { resolver.declared(scope, SymbolReference.of(it, signature)) }?.let { return it }
        }
    }

    private fun visit(scope: Scope, tree: IrTree, node: Int, isMember: Boolean) {
        val kind = tree.kind(node)
        if (!isMember && (kind == NodeKind.CLASS || kind == NodeKind.FUNCTION)) scope.declare(tree, node)
        val holdsMembers = kind in HOLDERS
        for (slot in ChildSlots.of(kind)) tree.forEachChild(node, slot) { visit(scope, tree, it, holdsMembers) }
        Bodies.decode(scope.source, tree, node)?.let { visit(scope, tree, it, isMember = false) }
    }

    private companion object {
        val HOLDERS = setOf(NodeKind.CLASS, NodeKind.PROPERTY, NodeKind.ENUM_ENTRY)
    }
}
