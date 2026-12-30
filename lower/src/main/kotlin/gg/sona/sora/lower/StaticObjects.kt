package gg.sona.sora.lower

import gg.sona.sora.klib.ClassKind
import gg.sona.sora.klib.ConstKind
import gg.sona.sora.klib.IrDecoder
import gg.sona.sora.klib.IrTree
import gg.sona.sora.klib.NodeKind
import gg.sona.sora.klib.Slot
import gg.sona.sora.klib.SymbolReference

internal class StaticObjects(private val program: ProgramLowering, private val order: SetupOrder, private val isConstant: (Declaration) -> Boolean) {
    private val known = HashMap<Declaration, StaticValue?>()
    private val counts = HashMap<Declaration, Int>()

    fun of(field: Declaration): StaticValue? {
        if (field in known) return known[field]
        known[field] = null
        return initial(field, field, emptyMap()).also { known[field] = it }
    }

    private fun initial(root: Declaration, field: Declaration, arguments: Map<Int, StaticValue>): StaticValue? {
        val body = field[Slot.INITIALIZER]
        if (body == IrTree.NONE) return null
        val tree = IrTree()
        val node = field.source.file.expressionBody(body, field[Slot.START_OFFSET], IrDecoder(tree))
        return evaluate(root, field.scope, tree, node, program.types.ofField(field), arguments)
    }

    private fun evaluate(
        root: Declaration, scope: Scope, tree: IrTree, node: Int, expected: Representation, arguments: Map<Int, StaticValue>,
    ): StaticValue? {
        val value = when (tree.kind(node)) {
            NodeKind.CONST, NodeKind.CALL -> constant(scope.source, tree, node)
            NodeKind.GET_VALUE -> arguments[tree[node, Slot.SYMBOL]]
            NodeKind.CONSTRUCTOR_CALL -> construct(root, scope, tree, node, arguments)
            else -> null
        } ?: return null
        val isFitting = if (value.isNull) expected.isReference else value.kind == expected.kind
        return value.takeIf { isFitting }
    }

    private fun constant(source: SourceFile, tree: IrTree, node: Int): StaticValue? {
        val constant = ConstantValue.of(source, tree, node) ?: return null
        return when (constant.kind) {
            ConstKind.NULL -> StaticValue.NULL
            ConstKind.STRING -> StaticValue(ValueKind.REFERENCE, program.string(source.string(constant.bits.toInt())).toLong())
            else -> StaticValue(ValueKind.valueOf(constant.kind.name), constant.bits)
        }
    }

    private fun construct(root: Declaration, scope: Scope, tree: IrTree, node: Int, outer: Map<Int, StaticValue>): StaticValue? {
        val constructor = program.resolver.declared(scope, SymbolReference(tree[node, Slot.SYMBOL])) ?: return null
        val type = constructor.owner?.takeIf(::isPlain) ?: return null
        if (constructor.source !== type.source || type.companion?.let { it !== root.owner && !isConstant(it) } == true || !order.isQuiet(type)) return null
        val arguments = HashMap<Int, StaticValue>()
        val parameters = constructor.parameters.iterator()
        tree.forEachChild(node, Slot.ARGUMENTS) { argument ->
            if (!parameters.hasNext()) return null
            val parameter = parameters.next()
            val value = evaluate(root, scope, tree, argument, program.types.ofParameter(constructor, parameter), outer) ?: return null
            arguments[constructor.tree[parameter, Slot.SYMBOL]] = value
        }
        if (parameters.hasNext() || !onlyStoresFields(constructor)) return null
        if (program.types.tuples.componentsOf(type) != null) return null
        if (program.types.isUnboxed(type)) return arguments.values.singleOrNull()
        return create(root, type, arguments)
    }

    private fun create(root: Declaration, type: Declaration, arguments: Map<Int, StaticValue>): StaticValue? {
        val shape = program.shapes.of(type)
        val values = LinkedHashMap<FieldSlot, StaticValue>()
        for (slot in shape.own) {
            val field = checkNotNull(slot.declaration)
            if (field[Slot.INITIALIZER] != IrTree.NONE) values[slot] = initial(root, field, arguments) ?: return null
        }
        val isFrozen = shape.own.all { checkNotNull(it.declaration).field.isFinal && !it.representation.isReference }
        val number = counts.merge(root, 1, Int::plus)
        val name = "constant:${root.name}#$number"
        val instance = program.statics.instance(name, program.classes.of(type).typeInfo, shape, values, storesConstants = false, isFrozen)
        return StaticValue(ValueKind.REFERENCE, instance.toLong())
    }

    private fun isPlain(type: Declaration): Boolean =
        type.classFlags.kind == ClassKind.CLASS && !type.classFlags.isInner && !type.isLocal && ArrayType.of(type.name) == null &&
            program.resolver.superclass(type) == null && type.members.none { it.kind == NodeKind.ANONYMOUS_INITIALIZER }

    private fun onlyStoresFields(constructor: Declaration): Boolean {
        val body = constructor[Slot.BODY]
        if (body == IrTree.NONE) return false
        val tree = IrTree()
        val node = constructor.source.file.statementBody(body, constructor[Slot.START_OFFSET], IrDecoder(tree))
        var initializes = false
        tree.forEachChild(node, Slot.STATEMENTS) { statement ->
            when (tree.kind(statement)) {
                NodeKind.INSTANCE_INITIALIZER_CALL -> initializes = true
                NodeKind.DELEGATING_CONSTRUCTOR_CALL ->
                    if (constructor.source.name(SymbolReference(tree[statement, Slot.SYMBOL])) != ANY_CONSTRUCTOR) return false
                else -> return false
            }
        }
        return initializes
    }

    private companion object {
        const val ANY_CONSTRUCTOR = "kotlin/Any.<init>"
    }
}
