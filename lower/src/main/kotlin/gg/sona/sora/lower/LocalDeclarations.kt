package gg.sona.sora.lower

import gg.sona.sora.klib.ChildSlots
import gg.sona.sora.klib.IrTree
import gg.sona.sora.klib.NodeKind
import gg.sona.sora.klib.SymbolReference

internal class LocalDeclarations(private val scope: Scope, private val tree: IrTree) {
    private val pending = ArrayList<Int>()

    fun add(body: Int): Int = body.also(pending::add)

    fun declareFor(symbol: SymbolReference) {
        if (pending.isEmpty() || scope[symbol] != null || !scope.source.isPrivate(symbol)) return
        pending.forEach(::declare)
        pending.clear()
    }

    private fun declare(node: Int) {
        val kind = tree.kind(node)
        if (kind == NodeKind.CLASS || kind == NodeKind.FUNCTION) {
            scope.declare(tree, node)
            return
        }
        for (slot in ChildSlots.of(kind)) tree.forEachChild(node, slot, ::declare)
    }
}
