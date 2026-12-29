package gg.sona.sora.lower

import gg.sona.sora.klib.IrDecoder
import gg.sona.sora.klib.IrTree
import gg.sona.sora.klib.NodeKind
import gg.sona.sora.klib.Nullability
import gg.sona.sora.klib.Slot
import gg.sona.sora.klib.SymbolKind
import gg.sona.sora.klib.SymbolReference
import gg.sona.sora.klib.TypeProjection
import gg.sona.sora.klib.Variance

internal class TypeMangler(private val mangler: Mangler, private val resolver: Resolver, private val scope: Scope) {
    fun name(type: Int, containers: List<Declaration?>): String = name(type) { reference(it, containers) }

    fun arguments(tree: IrTree, node: Int, parameter: (SymbolReference) -> String): List<String> {
        val block = tree[node, Slot.TYPE_PROJECTIONS]
        return List(tree.count(block)) { index ->
            val projection = TypeProjection(tree.element(block, index))
            if (projection.isStar) return@List "*"
            val argument = name(projection.type, parameter)
            when (projection.variance) {
                Variance.INVARIANT -> argument
                Variance.IN -> "in|$argument"
                Variance.OUT -> "out|$argument"
            }
        }
    }

    private fun name(type: Int, parameter: (SymbolReference) -> String): String {
        val tree = IrTree(64)
        val decoded = scope.source.file.type(type, IrDecoder(tree))
        if (tree.kind(decoded) == NodeKind.DEFINITELY_NOT_NULL_TYPE) return name(tree.element(tree[decoded, Slot.INTERSECTED_TYPES], 0), parameter)
        if (tree.kind(decoded) != NodeKind.SIMPLE_TYPE) return "<dynamic>"
        val symbol = SymbolReference(tree[decoded, Slot.SYMBOL])
        val name = if (symbol.kind == SymbolKind.CLASS) className(symbol) else parameter(symbol)
        val arguments = arguments(tree, decoded, parameter)
        val isNullable = tree[decoded, Slot.NULLABILITY] == Nullability.MARKED_NULLABLE.ordinal
        return buildString {
            append(name)
            if (arguments.isNotEmpty()) arguments.joinTo(this, ",", "<", ">")
            if (isNullable && !endsWith('?')) append('?')
        }
    }

    private fun className(symbol: SymbolReference): String {
        val local = scope[symbol]?.takeIf { it.isLocal } ?: return scope.source.name(symbol).replace('/', '.').removePrefix(".")
        return buildString {
            append(scope.source.packageName)
            for (container in LocalContainers.of(local, resolver).asReversed() + local) {
                when (container.kind) {
                    NodeKind.FUNCTION, NodeKind.CONSTRUCTOR -> append('#').append(container.simpleName)
                    NodeKind.FIELD -> append(container.parent?.takeIf { it.kind == NodeKind.PROPERTY }?.let(mangler::propertyName).orEmpty())
                    NodeKind.ANONYMOUS_INITIALIZER -> segment(initializerName(container))
                    else -> segment(container.simpleName)
                }
            }
        }
    }

    private fun StringBuilder.segment(name: String) {
        if (isNotEmpty()) append('.')
        append(name)
    }

    private fun initializerName(initializer: Declaration): String {
        val all = initializer.owner?.members.orEmpty().filter { it.kind == NodeKind.ANONYMOUS_INITIALIZER }
        return if (all.size > 1) "<ANI>$${all.indexOf(initializer)}" else "<ANI>"
    }

    companion object {
        fun reference(symbol: SymbolReference, containers: List<Declaration?>): String {
            containers.forEachIndexed { index, container ->
                val position = container?.let { Mangler.parameterIndex(it, symbol.code) } ?: -1
                if (position >= 0) return "$index:$position"
            }
            return "?"
        }
    }
}
