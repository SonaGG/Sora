package gg.sona.sora.lower

import gg.sona.sora.klib.FunctionInterfaceBuilder
import gg.sona.sora.klib.IrDecoder
import gg.sona.sora.klib.IrTree
import gg.sona.sora.klib.NodeKind
import gg.sona.sora.klib.Nullability
import gg.sona.sora.klib.Slot
import gg.sona.sora.klib.SymbolKind
import gg.sona.sora.klib.SymbolReference

internal class TypeBounds(private val resolver: Resolver) {
    fun of(scope: Scope, type: Int, container: Declaration?): Bounds {
        if (type == FunctionInterfaceBuilder.ANY_TYPE) return UNKNOWN
        val tree = IrTree(64)
        val node = scope.source.file.type(type, IrDecoder(tree))
        if (tree.kind(node) == NodeKind.DEFINITELY_NOT_NULL_TYPE) {
            return of(scope, tree.element(tree[node, Slot.INTERSECTED_TYPES], 0), container).copy(acceptsNull = false)
        }
        if (tree.kind(node) != NodeKind.SIMPLE_TYPE) return UNKNOWN
        val symbol = SymbolReference(tree[node, Slot.SYMBOL])
        val isNullable = tree[node, Slot.NULLABILITY] == Nullability.MARKED_NULLABLE.ordinal
        if (symbol.kind == SymbolKind.CLASS) return Bounds(listOf(resolver.resolve(scope, symbol)), isNullable)
        val argument = scope.typeArgument(symbol)?.takeIf(TypeArgument::isReified)
        val bounds = if (argument != null) of(argument.scope, argument.type, null) else ofParameter(symbol, container)
        val isNotNull = tree[node, Slot.NULLABILITY] == Nullability.DEFINITELY_NOT_NULL.ordinal
        return bounds.copy(acceptsNull = !isNotNull && (isNullable || bounds.acceptsNull))
    }

    fun missing(actual: Bounds, expected: Bounds): List<Declaration> =
        expected.types.filter { type -> type.name !in UNCHECKED && actual.types.none { resolver.isSubclass(it, type) } }

    private fun ofParameter(symbol: SymbolReference, container: Declaration?): Bounds {
        if (container == null) return UNKNOWN
        for (owner in listOf(container) + LocalContainers.of(container, resolver)) {
            val index = Mangler.parameterIndex(owner, symbol.code)
            if (index < 0) continue
            val block = owner.tree[owner.typeParameters[index], Slot.SUPER_TYPES]
            val bounds = List(owner.tree.count(block)) { of(owner.scope, owner.tree.element(block, it), owner) }
            return Bounds(bounds.flatMap(Bounds::types).distinct(), bounds.all(Bounds::acceptsNull))
        }
        return UNKNOWN
    }

    companion object {
        private val UNCHECKED = setOf("kotlin/Any", "kotlin/Unit")
        val UNKNOWN = Bounds(emptyList(), acceptsNull = true)
    }
}
