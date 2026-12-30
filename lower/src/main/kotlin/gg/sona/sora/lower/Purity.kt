package gg.sona.sora.lower

import gg.sona.sora.klib.ConstKind
import gg.sona.sora.klib.IrDecoder
import gg.sona.sora.klib.IrTree
import gg.sona.sora.klib.NodeKind
import gg.sona.sora.klib.Slot
import gg.sona.sora.klib.SymbolReference
import gg.sona.sora.klib.TypeOperator

internal class Purity(private val program: ProgramLowering) {
    private val known = HashMap<Declaration, Boolean>()

    fun ofInitializer(field: Declaration): Boolean {
        val body = field[Slot.INITIALIZER]
        if (body == IrTree.NONE) return true
        val tree = IrTree()
        return isPure(field.source, tree, field.source.file.expressionBody(body, field[Slot.START_OFFSET], IrDecoder(tree)))
    }

    private fun isPure(source: SourceFile, tree: IrTree, node: Int): Boolean = when (tree.kind(node)) {
        NodeKind.CONST, NodeKind.GET_VALUE -> true
        NodeKind.RICH_FUNCTION_REFERENCE -> all(source, tree, node, Slot.ARGUMENTS)
        NodeKind.VARARG -> all(source, tree, node, Slot.ELEMENTS)
        NodeKind.BLOCK, NodeKind.COMPOSITE, NodeKind.BLOCK_BODY -> all(source, tree, node, Slot.STATEMENTS)
        NodeKind.WHEN -> all(source, tree, node, Slot.BRANCHES)
        NodeKind.BRANCH -> isPure(source, tree, tree[node, Slot.CONDITION]) && isPure(source, tree, tree[node, Slot.VALUE])
        NodeKind.VARIABLE -> tree[node, Slot.INITIAL_VALUE].let { (it == IrTree.NONE || isPure(source, tree, it)) && !isClosed(source, tree, node) }
        NodeKind.RETURN -> isPure(source, tree, tree[node, Slot.VALUE])
        NodeKind.TYPE_OPERATOR -> TypeOperator.entries[tree[node, Slot.OPERATOR]] in CONVERSIONS && isPure(source, tree, tree[node, Slot.VALUE])
        NodeKind.GET_FIELD -> isPureRead(source, tree, node)
        NodeKind.CONSTRUCTOR_CALL, NodeKind.DELEGATING_CONSTRUCTOR_CALL -> all(source, tree, node, Slot.ARGUMENTS) && constructs(source, tree, node)
        NodeKind.CALL -> all(source, tree, node, Slot.ARGUMENTS) && computes(source, tree, node)
        else -> false
    }

    private fun isPureRead(source: SourceFile, tree: IrTree, node: Int): Boolean {
        val field = declared(source, tree, node) ?: return false
        if (!field.field.isFinal) return false
        if (!field.field.isStatic) return isPure(source, tree, tree[node, Slot.RECEIVER])
        return field.source === source && field.owner == null || field.constant?.isImmediate(program.types.ofField(field)) == true
    }

    private fun constructs(source: SourceFile, tree: IrTree, node: Int): Boolean {
        val constructor = declared(source, tree, node) ?: return false
        val type = constructor.owner ?: return false
        if (type.name == "kotlin/Any") return true
        if (ArrayType.of(type.name) == null) return known(constructor) { constructor.source === type.source && initializes(constructor, type) }
        val size = tree[node, Slot.ARGUMENTS]
        return tree.next(size) == IrTree.NONE && tree.kind(size) == NodeKind.CONST && tree[size, Slot.CONST_KIND] == ConstKind.INT.ordinal &&
            tree[size, Slot.CONST_LOW] in 0..MAXIMUM_SIZE
    }

    private fun initializes(constructor: Declaration, type: Declaration): Boolean {
        if (type.companion != null || type.members.any { it.kind == NodeKind.ANONYMOUS_INITIALIZER }) return false
        if (program.storages.of(type).initializer != null || !type.fields.all(::ofInitializer)) return false
        val tree = IrTree()
        val body = body(constructor, tree) ?: return false
        var isPure = true
        tree.forEachChild(body, Slot.STATEMENTS) { statement ->
            isPure = isPure && (tree.kind(statement) == NodeKind.INSTANCE_INITIALIZER_CALL || isPure(constructor.source, tree, statement))
        }
        return isPure
    }

    private fun computes(source: SourceFile, tree: IrTree, node: Int): Boolean {
        val name = source.name(SymbolReference(tree[node, Slot.SYMBOL]))
        if (name in ARRAY_FACTORIES) return true
        if (name.startsWith(BUILTIN)) return name.removePrefix(BUILTIN).substringBefore('.') in NUMBERS && name.substringAfterLast('.') in OPERATORS
        val callee = declared(source, tree, node) ?: return false
        if (callee.kind != NodeKind.FUNCTION || callee.isVirtual || callee.isSuspend || callee.owner != null || callee.parameters.any { isClosed(callee.source, callee.tree, it) }) return false
        return known(callee) { callee.source === source && IrTree().let { inner -> body(callee, inner)?.let { isPure(callee.source, inner, it) } == true } }
    }

    private fun isClosed(source: SourceFile, tree: IrTree, variable: Int): Boolean = program.closings.closer(source, tree[variable, Slot.SYMBOL]) != null

    private fun body(function: Declaration, tree: IrTree): Int? =
        function[Slot.BODY].takeIf { it != IrTree.NONE }?.let { function.source.file.statementBody(it, function[Slot.START_OFFSET], IrDecoder(tree)) }

    private fun declared(source: SourceFile, tree: IrTree, node: Int): Declaration? =
        program.resolver.declared(source.scope, SymbolReference(tree[node, Slot.SYMBOL]))

    private fun all(source: SourceFile, tree: IrTree, node: Int, slot: Int): Boolean {
        tree.forEachChild(node, slot) { if (!isPure(source, tree, it)) return false }
        return true
    }

    private inline fun known(declaration: Declaration, compute: () -> Boolean): Boolean {
        known[declaration]?.let { return it }
        known[declaration] = false
        return compute().also { known[declaration] = it }
    }

    private companion object {
        const val MAXIMUM_SIZE = 65_536
        const val BUILTIN = "kotlin/"
        val CONVERSIONS = setOf(TypeOperator.IMPLICIT_CAST, TypeOperator.IMPLICIT_COERCION_TO_UNIT)
        val ARRAY_FACTORIES = setOf("arrayOf", "intArrayOf", "longArrayOf", "floatArrayOf", "doubleArrayOf", "byteArrayOf", "charArrayOf", "shortArrayOf", "booleanArrayOf")
            .mapTo(HashSet()) { "kotlin/$it" }
        val NUMBERS = setOf("Byte", "Short", "Int", "Long", "Float", "Double")
        val OPERATORS = setOf("plus", "minus", "times", "shl", "shr", "ushr", "and", "or", "xor", "inv", "unaryMinus")
    }
}
