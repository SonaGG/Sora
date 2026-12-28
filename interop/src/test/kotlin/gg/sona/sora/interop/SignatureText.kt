package gg.sona.sora.interop

import gg.sona.sora.klib.IrDecoder
import gg.sona.sora.klib.IrFile
import gg.sona.sora.klib.IrTree
import gg.sona.sora.klib.NodeKind
import gg.sona.sora.klib.Slot

internal class SignatureText(private val file: IrFile) {
    private val cache = HashMap<Int, String>()

    fun of(signature: Int): String = cache.getOrPut(signature) { render(signature, isFull = true) }

    fun name(signature: Int): String = of(signature).substringBefore('|')

    private fun render(signature: Int, isFull: Boolean): String {
        val decoder = IrDecoder()
        val tree = decoder.tree
        val node = file.signature(signature, decoder)
        val name = when (val kind = tree.kind(node)) {
            NodeKind.COMMON_SIGNATURE ->
                "${file.qualifiedName(tree, tree[node, Slot.PACKAGE_NAME])}/${file.qualifiedName(tree, tree[node, Slot.DECLARATION_NAME])}"
            NodeKind.ACCESSOR_SIGNATURE -> "${name(tree[node, Slot.CONTAINER])}.${file.string(tree[node, Slot.ACCESSOR_NAME])}"
            NodeKind.FILE_LOCAL_SIGNATURE -> return "${name(tree[node, Slot.CONTAINER])}.field"
            NodeKind.SCOPE_LOCAL_SIGNATURE -> return "$${tree.long(node, Slot.HASH_LOW)}"
            NodeKind.COMPOSITE_SIGNATURE -> return "${name(tree[node, Slot.CONTAINER])}${render(tree[node, Slot.INNER], isFull = false)}"
            NodeKind.LOCAL_SIGNATURE -> return "${file.qualifiedName(tree, tree[node, Slot.DECLARATION_NAME])}${hash(tree, node)}"
            else -> return kind.name
        }
        return if (isFull) "$name|${hash(tree, node)}[${tree[node, Slot.FLAGS].toString(2)}]" else name
    }

    private fun hash(tree: IrTree, node: Int): String =
        if (tree[node, Slot.HAS_HASH] == 0) "null" else tree.long(node, Slot.HASH_LOW).toString()
}
