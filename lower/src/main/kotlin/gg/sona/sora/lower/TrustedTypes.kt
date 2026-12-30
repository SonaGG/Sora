package gg.sona.sora.lower

import gg.sona.sora.klib.Modality
import gg.sona.sora.klib.NodeKind
import gg.sona.sora.klib.Nullability
import gg.sona.sora.klib.Slot
import gg.sona.sora.klib.SymbolKind
import gg.sona.sora.klib.SymbolReference
import gg.sona.sora.mir.MirBuilder

internal class TrustedTypes(private val program: ProgramLowering) {
    private val numbers = HashMap<Declaration, Int>()
    private val types = ArrayList<Declaration>()
    private val small = HashMap<Declaration, Boolean>()

    fun narrow(context: LoweringContext, node: Int, value: Int): Int {
        if (program.checksCasts || !program.collects || value == Flow.NONE || !context.flow.isReachable || context.tree.kind(node) !in NARROWED || isCertain(context.builder, value)) return value
        val type = context.tree[node, Slot.TYPE]
        val declaration = program.types.declaration(context.scope, type) ?: return value
        if (!small.getOrPut(declaration) { isSmall(declaration) }) return value
        val number = numbers.getOrPut(declaration) { types.size.also { types.add(declaration) } }
        return context.builder.known(value, number, acceptsNull(context.scope, type))
    }

    fun typeOf(number: Int): Int? = program.classes.find(types[number])?.typeInfo?.takeIf { !program.fields.hasIdentity(it) }

    private fun isCertain(builder: MirBuilder, value: Int): Boolean =
        builder.isKnown(value) || builder.calls(value, program.runtime.create) || builder.calls(value, program.runtime.allocate)

    private fun acceptsNull(scope: Scope, type: Int): Boolean {
        val (tree, node) = scope.source.type(type)
        if (tree[node, Slot.NULLABILITY] == Nullability.MARKED_NULLABLE.ordinal) return true
        val symbol = SymbolReference(tree[node, Slot.SYMBOL])
        return symbol.kind != SymbolKind.CLASS && scope.typeArgument(symbol)?.let { acceptsNull(it.scope, it.type) } != false
    }

    private fun isSmall(type: Declaration): Boolean {
        if (type.kind != NodeKind.CLASS || type.classFlags.isValue || type.classFlags.modality != Modality.FINAL || program.resolver.superclass(type) != null) return false
        val fields = type.fields
        return fields.size in 1..MOST_FIELDS && fields.all { it.field.isFinal }
    }

    private companion object {
        const val MOST_FIELDS = 4
        val NARROWED = setOf(NodeKind.CALL, NodeKind.TYPE_OPERATOR, NodeKind.BLOCK, NodeKind.WHEN, NodeKind.RETURNABLE_BLOCK, NodeKind.INLINED_FUNCTION_BLOCK)
    }
}
