package gg.sona.sora.lower

import gg.sona.sora.klib.IrDecoder
import gg.sona.sora.klib.IrTree
import gg.sona.sora.klib.NodeKind
import gg.sona.sora.klib.Slot
import gg.sona.sora.klib.SymbolKind
import gg.sona.sora.klib.SymbolReference

internal class LocalMemberSignature(val owners: List<SymbolReference>, val hash: Long) {
    companion object {
        fun read(source: SourceFile, signature: Int): LocalMemberSignature? {
            val tree = IrTree(64)
            val decoder = IrDecoder(tree)
            val node = source.file.signature(signature, decoder)
            if (tree.kind(node) != NodeKind.FILE_LOCAL_SIGNATURE) return null
            val container = tree[node, Slot.CONTAINER]
            val outer = source.file.signature(container, decoder)
            val containers = if (tree.kind(outer) == NodeKind.FILE_LOCAL_SIGNATURE) listOf(container, tree[outer, Slot.CONTAINER]) else listOf(container)
            return LocalMemberSignature(containers.map { SymbolReference.of(SymbolKind.CLASS, it) }, tree.long(node, Slot.HASH_LOW))
        }
    }
}
