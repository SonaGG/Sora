package gg.sona.sora.lower

import gg.sona.sora.klib.CityHash
import gg.sona.sora.klib.IrDecoder
import gg.sona.sora.klib.IrTree
import gg.sona.sora.klib.NodeKind
import gg.sona.sora.klib.Slot

internal class MemberSignature(
    val packageName: String,
    val owner: String,
    val member: String,
    val hash: Long?,
    val flags: Int,
    val description: String?,
    val isPrivate: Boolean,
) {
    val parameterCount: Int? get() = description?.let(::countParameters)

    fun describes(text: String): Boolean = if (description == null) CityHash.of(text) == hash else text == description

    companion object {
        fun read(source: SourceFile, signature: Int): MemberSignature? {
            val tree = IrTree(64)
            val decoder = IrDecoder(tree)
            val file = source.file
            val root = file.signature(signature, decoder)
            val isPrivate = tree.kind(root) == NodeKind.COMPOSITE_SIGNATURE
            val node = if (isPrivate) file.signature(tree[root, Slot.INNER], decoder) else root
            val isAccessor = tree.kind(node) == NodeKind.ACCESSOR_SIGNATURE
            val named = if (isAccessor) file.signature(tree[node, Slot.CONTAINER], decoder) else node
            if (tree.kind(named) != NodeKind.COMMON_SIGNATURE) return null
            val path = file.qualifiedName(tree, tree[named, Slot.DECLARATION_NAME])
            if ('.' !in path) return null
            val name = path.substringAfterLast('.')
            return MemberSignature(
                file.qualifiedName(tree, tree[named, Slot.PACKAGE_NAME]),
                path.substringBeforeLast('.'),
                if (isAccessor) "$name.${file.string(tree[node, Slot.ACCESSOR_NAME])}" else name,
                if (tree[node, Slot.HAS_HASH] != 0) tree.long(node, Slot.HASH_LOW) else null,
                tree[node, Slot.FLAGS],
                file.signatureDescription(tree[node, Slot.DEBUG_INFO]),
                isPrivate,
            )
        }

        private fun countParameters(description: String): Int {
            var depth = 0
            var count = 0
            for (character in description.substringAfter('(')) {
                when (character) {
                    '(', '<' -> depth++
                    '>' -> depth--
                    ')' -> if (depth-- == 0) return count
                    ';' -> if (depth == 0) count++
                    else -> if (count == 0) count = 1
                }
            }
            return count
        }
    }
}
