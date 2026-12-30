package gg.sona.sora.lower

import gg.sona.sora.klib.IrDecoder
import gg.sona.sora.klib.IrTree
import gg.sona.sora.klib.NodeKind
import gg.sona.sora.klib.Slot

internal class NamedCode(
    val source: SourceFile,
    val tree: IrTree,
    val names: LocalNames,
    val lambdas: Map<Int, NamedLambda> = emptyMap(),
    val instance: NamedCode? = null,
    val type: Int = IrTree.NONE,
) {
    fun origin(node: Int): String? = tree[node, Slot.ORIGIN].takeIf { it != IrTree.NONE }?.let(source::string)

    fun name(node: Int): String = source.string(tree[node, Slot.NAME])

    fun within(type: Int) = NamedCode(source, tree, names, lambdas, this, type)

    inline fun body(node: Int, visit: NamedCode.(Int) -> Unit) {
        val slot = if (tree.kind(node) in CALLABLE) Slot.BODY else Slot.INITIALIZER
        val body = tree[node, slot]
        if (body == IrTree.NONE) return
        val inner = IrTree()
        val start = tree[node, Slot.START_OFFSET]
        val decoder = IrDecoder(inner)
        val root = if (slot == Slot.BODY) source.file.statementBody(body, start, decoder) else source.file.expressionBody(body, start, decoder)
        NamedCode(source, inner, names, lambdas, instance, type).visit(root)
    }

    companion object {
        val CALLABLE = setOf(NodeKind.FUNCTION, NodeKind.CONSTRUCTOR, NodeKind.ANONYMOUS_INITIALIZER)
    }
}
