package gg.sona.sora.lower

import gg.sona.sora.klib.IrDecoder
import gg.sona.sora.klib.IrFile
import gg.sona.sora.klib.IrTree
import gg.sona.sora.klib.NodeKind
import gg.sona.sora.klib.Slot

internal class SignatureName(private val file: IrFile) {
    private val tree = IrTree(64)
    private val decoder = IrDecoder(tree)

    fun of(signature: Int): String {
        val node = file.signature(signature, decoder)
        return when (tree.kind(node)) {
            NodeKind.COMMON_SIGNATURE -> {
                val packageName = file.qualifiedName(tree, tree[node, Slot.PACKAGE_NAME])
                "$packageName/${file.qualifiedName(tree, tree[node, Slot.DECLARATION_NAME])}"
            }
            NodeKind.ACCESSOR_SIGNATURE -> {
                val accessor = file.string(tree[node, Slot.ACCESSOR_NAME])
                "${of(tree[node, Slot.CONTAINER])}.$accessor"
            }
            NodeKind.COMPOSITE_SIGNATURE -> of(tree[node, Slot.INNER])
            NodeKind.FILE_LOCAL_SIGNATURE -> "${of(tree[node, Slot.CONTAINER])}$PRIVATE_MARK$signature"
            else -> "$LOCAL_PREFIX$signature"
        }
    }

    companion object {
        private const val PRIVATE_MARK = '#'
        const val LOCAL_PREFIX = "local#"
    }
}
