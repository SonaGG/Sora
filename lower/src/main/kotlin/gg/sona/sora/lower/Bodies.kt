package gg.sona.sora.lower

import gg.sona.sora.klib.IrDecoder
import gg.sona.sora.klib.IrTree
import gg.sona.sora.klib.NodeKind
import gg.sona.sora.klib.Slot

internal object Bodies {
    fun decode(source: SourceFile, tree: IrTree, node: Int): Int? {
        val start = tree[node, Slot.START_OFFSET]
        return when (tree.kind(node)) {
            NodeKind.FUNCTION, NodeKind.CONSTRUCTOR, NodeKind.ANONYMOUS_INITIALIZER ->
                tree[node, Slot.BODY].takeIf { it != IrTree.NONE }?.let { source.file.statementBody(it, start, IrDecoder(tree)) }
            NodeKind.FIELD, NodeKind.VALUE_PARAMETER ->
                tree[node, Slot.INITIALIZER].takeIf { it != IrTree.NONE }?.let { source.file.expressionBody(it, start, IrDecoder(tree)) }
            else -> null
        }
    }
}
