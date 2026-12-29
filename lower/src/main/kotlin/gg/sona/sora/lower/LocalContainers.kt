package gg.sona.sora.lower

import gg.sona.sora.klib.IrDecoder
import gg.sona.sora.klib.IrTree
import gg.sona.sora.klib.NodeKind
import gg.sona.sora.klib.Slot
import gg.sona.sora.klib.SymbolKind
import gg.sona.sora.klib.SymbolReference

internal object LocalContainers {
    val KINDS = listOf(
        SymbolKind.FUNCTION, SymbolKind.CLASS, SymbolKind.CONSTRUCTOR, SymbolKind.FIELD, SymbolKind.STANDALONE_FIELD,
        SymbolKind.ANONYMOUS_INITIALIZER,
    )

    fun of(declaration: Declaration, resolver: Resolver): List<Declaration> =
        generateSequence(enclosing(declaration, resolver)) { enclosing(it, resolver) }.toList()

    private fun enclosing(declaration: Declaration, resolver: Resolver): Declaration? {
        if (declaration.isSynthetic || declaration.owner != null || !declaration.isLocal) return declaration.owner
        val tree = IrTree(64)
        var signature = declaration.symbol.signature
        while (true) {
            val node = declaration.source.file.signature(signature, IrDecoder(tree))
            if (tree.kind(node) != NodeKind.FILE_LOCAL_SIGNATURE) return null
            signature = tree[node, Slot.CONTAINER]
            KINDS.firstNotNullOfOrNull { resolver.declared(declaration.scope, SymbolReference.of(it, signature)) }?.let { return it }
        }
    }
}
