package gg.sona.sora.lower

import gg.sona.sora.klib.IrDecoder
import gg.sona.sora.klib.IrTree
import gg.sona.sora.klib.NodeKind
import gg.sona.sora.klib.Slot
import gg.sona.sora.klib.SymbolKind
import gg.sona.sora.klib.SymbolReference

internal object LocalContainers {
    private val KINDS = listOf(SymbolKind.FUNCTION, SymbolKind.CLASS)

    fun of(declaration: Declaration, resolver: Resolver): List<Declaration> = buildList {
        if (declaration.isSynthetic) return@buildList
        val tree = IrTree(64)
        var signature = declaration.symbol.signature
        while (true) {
            val node = declaration.source.file.signature(signature, IrDecoder(tree))
            if (tree.kind(node) != NodeKind.FILE_LOCAL_SIGNATURE) break
            signature = tree[node, Slot.CONTAINER]
            KINDS.firstNotNullOfOrNull { resolver.declared(declaration.scope, SymbolReference.of(it, signature)) }?.let(::add)
        }
        generateSequence((lastOrNull() ?: declaration).owner) { it.owner }.forEach(::add)
    }
}
