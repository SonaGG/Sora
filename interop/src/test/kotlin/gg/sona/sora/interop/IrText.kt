package gg.sona.sora.interop

import gg.sona.sora.klib.ConstKind
import gg.sona.sora.klib.IrDecoder
import gg.sona.sora.klib.IrFile
import gg.sona.sora.klib.IrTree
import gg.sona.sora.klib.NodeKind
import gg.sona.sora.klib.Nullability
import gg.sona.sora.klib.Slot
import gg.sona.sora.klib.SymbolReference
import gg.sona.sora.klib.SyntheticBodyKind
import gg.sona.sora.klib.TypeProjection

internal class IrText(private val file: IrFile) {
    private val signatures = SignatureText(file)
    private val types = HashMap<Int, String>()
    private val output = StringBuilder()
    private var indent = 0

    var bodyCount = 0
        private set

    fun declaration(position: Int): String {
        output.clear()
        val decoder = IrDecoder()
        node(decoder.tree, file.declaration(position, decoder))
        return output.toString()
    }

    private fun node(tree: IrTree, node: Int) {
        val kind = tree.kind(node)
        repeat(indent) { output.append("  ") }
        output.append(kind.name).append(describe(tree, node, kind)).append('\n')
        indent++
        when (kind) {
            in NodeKind.ANONYMOUS_INITIALIZER..NodeKind.TYPE_ALIAS -> members(tree, node, kind)
            NodeKind.CALL, NodeKind.CONSTRUCTOR_CALL, NodeKind.DELEGATING_CONSTRUCTOR_CALL,
            NodeKind.ENUM_CONSTRUCTOR_CALL, NodeKind.ANNOTATION,
            -> list(tree, node, Slot.ARGUMENTS)
            NodeKind.BLOCK_BODY, NodeKind.BLOCK, NodeKind.WHEN, NodeKind.VARARG -> list(tree, node, Slot.STATEMENTS)
            NodeKind.RETURN, NodeKind.SET_VALUE -> child(tree, node, Slot.VALUE)
            NodeKind.GET_FIELD -> child(tree, node, Slot.RECEIVER)
            NodeKind.BRANCH -> children(tree, node, Slot.CONDITION, Slot.VALUE)
            NodeKind.WHILE -> children(tree, node, Slot.CONDITION, Slot.LOOP_BODY)
            else -> Unit
        }
        indent--
    }

    private fun members(tree: IrTree, node: Int, kind: NodeKind) {
        list(tree, node, Slot.ANNOTATIONS)
        when (kind) {
            NodeKind.CLASS -> {
                child(tree, node, Slot.THIS_RECEIVER)
                list(tree, node, Slot.DECLARATIONS)
            }
            NodeKind.FUNCTION, NodeKind.CONSTRUCTOR -> {
                list(tree, node, Slot.TYPE_PARAMETERS)
                children(tree, node, Slot.DISPATCH_RECEIVER, Slot.EXTENSION_RECEIVER)
                list(tree, node, Slot.PARAMETERS)
                body(tree[node, Slot.BODY]) { file.statementBody(tree[node, Slot.BODY], tree[node, Slot.START_OFFSET], it) }
            }
            NodeKind.PROPERTY -> children(tree, node, Slot.BACKING_FIELD, Slot.GETTER_FUNCTION, Slot.SETTER_FUNCTION)
            NodeKind.VARIABLE -> child(tree, node, Slot.INITIAL_VALUE)
            NodeKind.FIELD, NodeKind.ENUM_ENTRY, NodeKind.VALUE_PARAMETER ->
                body(tree[node, Slot.INITIALIZER]) { file.expressionBody(tree[node, Slot.INITIALIZER], tree[node, Slot.START_OFFSET], it) }
            else -> Unit
        }
    }

    private inline fun body(body: Int, decode: (IrDecoder) -> Int) {
        if (body == IrTree.NONE) return
        bodyCount++
        val decoder = IrDecoder()
        node(decoder.tree, decode(decoder))
    }

    private fun describe(tree: IrTree, node: Int, kind: NodeKind): String = buildString {
        val hasSymbol = kind == NodeKind.ANNOTATION || kind in NodeKind.ANONYMOUS_INITIALIZER..NodeKind.TYPE_ALIAS || kind in WITH_SYMBOL
        if (hasSymbol) append(' ').append(signatures.of(SymbolReference(tree[node, Slot.SYMBOL]).signature))
        if (kind in NodeKind.ANONYMOUS_INITIALIZER..NodeKind.TYPE_ALIAS) {
            append(" '").append(file.string(tree[node, Slot.NAME])).append("' ").append(tree[node, Slot.FLAGS].toString(16))
            append(' ').append(file.string(tree[node, Slot.ORIGIN]))
        }
        if (kind == NodeKind.CLASS || kind == NodeKind.TYPE_PARAMETER) tree.forEachElement(tree[node, Slot.SUPER_TYPES]) { append(" <: ").append(type(it)) }
        if (kind == NodeKind.CONST) append(' ').append(constant(tree, node))
        if (kind == NodeKind.SYNTHETIC_BODY) append(' ').append(SyntheticBodyKind.entries[tree[node, Slot.SYNTHETIC_KIND]])
        if (kind == NodeKind.ERROR_EXPRESSION) append(' ').append(file.string(tree[node, Slot.DESCRIPTION]))
        if (tree[node, Slot.TYPE] != IrTree.NONE) append(": ").append(type(tree[node, Slot.TYPE]))
        append(" @").append(tree[node, Slot.START_OFFSET])
    }

    private fun constant(tree: IrTree, node: Int): String = when (val kind = ConstKind.entries[tree[node, Slot.CONST_KIND]]) {
        ConstKind.STRING -> "\"${file.string(tree[node, Slot.CONST_LOW])}\""
        else -> "$kind ${tree.long(node, Slot.CONST_LOW)}"
    }

    private fun type(type: Int): String = types.getOrPut(type) {
        val decoder = IrDecoder()
        val tree = decoder.tree
        val node = file.type(type, decoder)
        val arguments = ArrayList<String>()
        tree.forEachElement(tree[node, Slot.TYPE_PROJECTIONS]) {
            val projection = TypeProjection(it)
            arguments += if (projection.isStar) "*" else "${projection.variance.name.lowercase()} ${type(projection.type)}"
        }
        val name = signatures.name(SymbolReference(tree[node, Slot.SYMBOL]).signature)
        val suffix = if (tree[node, Slot.NULLABILITY] == Nullability.MARKED_NULLABLE.ordinal) "?" else ""
        name + (if (arguments.isEmpty()) "" else arguments.joinToString(", ", "<", ">")) + suffix
    }

    private fun list(tree: IrTree, node: Int, slot: Int) = tree.forEachChild(node, slot) { node(tree, it) }

    private fun children(tree: IrTree, node: Int, vararg slots: Int) = slots.forEach { child(tree, node, it) }

    private fun child(tree: IrTree, node: Int, slot: Int) {
        if (tree[node, slot] != IrTree.NONE) node(tree, tree[node, slot])
    }

    private companion object {
        val WITH_SYMBOL = setOf(
            NodeKind.CALL, NodeKind.CONSTRUCTOR_CALL, NodeKind.DELEGATING_CONSTRUCTOR_CALL, NodeKind.ENUM_CONSTRUCTOR_CALL,
            NodeKind.INSTANCE_INITIALIZER_CALL, NodeKind.GET_VALUE, NodeKind.SET_VALUE, NodeKind.GET_FIELD,
            NodeKind.GET_ENUM_VALUE, NodeKind.CLASS_REFERENCE, NodeKind.RETURN,
        )
    }
}
