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

internal class Mangler(private val resolver: Resolver) {
    fun prefix(scope: Scope, signature: Int): String {
        val tree = IrTree(64)
        val file = scope.source.file
        val node = file.signature(signature, IrDecoder(tree))
        return when (tree.kind(node)) {
            NodeKind.FILE_LOCAL_SIGNATURE -> {
                val function = scope[SymbolReference.of(SymbolKind.FUNCTION, signature)]
                prefix(scope, tree[node, Slot.CONTAINER]) + function?.let(::signature).orEmpty()
            }
            NodeKind.COMPOSITE_SIGNATURE -> prefix(scope, tree[node, Slot.INNER])
            NodeKind.COMMON_SIGNATURE, NodeKind.ACCESSOR_SIGNATURE -> file.signatureDescription(tree[node, Slot.DEBUG_INFO]).orEmpty()
            else -> ""
        }
    }

    fun signature(function: Declaration): String = described(function) ?: compute(function)

    fun typeArguments(type: Declaration): Map<Declaration, List<String>> {
        val result = LinkedHashMap<Declaration, List<String>>()
        fun visit(current: Declaration) {
            val tree = IrTree(64)
            val block = current[Slot.SUPER_TYPES]
            val supertypes = resolver.supertypes(current)
            if (current.isSynthetic) return
            supertypes.forEachIndexed { index, supertype ->
                val node = current.source.file.type(current.tree.element(block, index), IrDecoder(tree))
                val own = result[current]
                result.putIfAbsent(supertype, arguments(current.scope, tree, node) { symbol ->
                    val position = parameterIndex(current, symbol)
                    if (position >= 0 && own != null) own.getOrNull(position).orEmpty() else reference(symbol, listOf(null) + enclosing(current))
                })
                visit(supertype)
            }
        }
        visit(type)
        return result
    }

    fun substitute(signature: String, arguments: List<String>): String = OWNER_PARAMETER.replace(signature) { match ->
        val argument = arguments.getOrNull(match.groupValues[1].toInt()) ?: match.value
        if (match.groupValues[2].isNotEmpty() && !argument.endsWith('?')) "$argument?" else argument
    }

    private fun described(function: Declaration): String? {
        if (function.isSynthetic) return null
        val tree = IrTree(64)
        val file = function.source.file
        var node = file.signature(function.symbol.signature, IrDecoder(tree))
        if (tree.kind(node) == NodeKind.COMPOSITE_SIGNATURE) node = file.signature(tree[node, Slot.INNER], IrDecoder(tree))
        val isNamed = tree.kind(node) == NodeKind.COMMON_SIGNATURE || tree.kind(node) == NodeKind.ACCESSOR_SIGNATURE
        return if (isNamed) file.signatureDescription(tree[node, Slot.DEBUG_INFO]) else null
    }

    private fun compute(function: Declaration): String = buildString {
        val tree = function.tree
        val containers = listOf(function) + enclosing(function)
        if (function.isSynthetic) {
            append("invoke(")
            function.parameters.drop(1).indices.joinTo(this, ";") { "1:$it" }
            append("){}")
            return@buildString
        }
        append(function.simpleName)
        parameters(function, Slot.CONTEXT_PARAMETERS, containers).takeIf { it.isNotEmpty() }?.let { append("($it)") }
        val receiver = function[Slot.EXTENSION_RECEIVER]
        if (receiver != IrTree.NONE) append('@').append(type(function.scope, tree[receiver, Slot.TYPE], containers))
        append('(').append(parameters(function, Slot.PARAMETERS, containers)).append(')')
        append('{')
        var index = 0
        tree.forEachChild(function.node, Slot.TYPE_PARAMETERS) { parameter ->
            if (index > 0) append(';')
            append(index++).append("§<")
            val bounds = tree[parameter, Slot.SUPER_TYPES]
            List(tree.count(bounds)) { type(function.scope, tree.element(bounds, it), containers) }.joinTo(this, "&")
            append('>')
        }
        append('}')
    }

    private fun parameters(function: Declaration, slot: Int, containers: List<Declaration?>): String = buildList {
        function.tree.forEachChild(function.node, slot) { parameter ->
            val isVararg = function.tree[parameter, Slot.VARARG_ELEMENT_TYPE] != IrTree.NONE
            add(type(function.scope, function.tree[parameter, Slot.TYPE], containers) + if (isVararg) "..." else "")
        }
    }.joinToString(";")

    private fun type(scope: Scope, type: Int, containers: List<Declaration?>): String = type(scope, type) { reference(it, containers) }

    private fun type(scope: Scope, type: Int, parameter: (SymbolReference) -> String): String {
        val tree = IrTree(64)
        val decoder = IrDecoder(tree)
        val decoded = scope.source.file.type(type, decoder)
        if (tree.kind(decoded) == NodeKind.DEFINITELY_NOT_NULL_TYPE) return type(scope, tree.element(tree[decoded, Slot.INTERSECTED_TYPES], 0), parameter)
        if (tree.kind(decoded) != NodeKind.SIMPLE_TYPE) return "<dynamic>"
        val symbol = SymbolReference(tree[decoded, Slot.SYMBOL])
        val name = if (symbol.kind == SymbolKind.CLASS) className(scope, symbol) else parameter(symbol)
        val arguments = arguments(scope, tree, decoded, parameter)
        val isNullable = tree[decoded, Slot.NULLABILITY] == Nullability.MARKED_NULLABLE.ordinal
        return buildString {
            append(name)
            if (arguments.isNotEmpty()) arguments.joinTo(this, ",", "<", ">")
            if (isNullable && !endsWith('?')) append('?')
        }
    }

    private fun arguments(scope: Scope, tree: IrTree, node: Int, parameter: (SymbolReference) -> String): List<String> {
        val block = tree[node, Slot.TYPE_PROJECTIONS]
        return List(tree.count(block)) { index ->
            val projection = TypeProjection(tree.element(block, index))
            if (projection.isStar) return@List "*"
            val argument = type(scope, projection.type, parameter)
            when (projection.variance) {
                Variance.INVARIANT -> argument
                Variance.IN -> "in|$argument"
                Variance.OUT -> "out|$argument"
            }
        }
    }

    private fun className(scope: Scope, symbol: SymbolReference): String {
        val local = scope[symbol]?.takeIf { it.isLocal } ?: return scope.source.name(symbol).replace('/', '.').removePrefix(".")
        val containers = enclosing(local)
        val packageName = scope.source.packageName
        return buildString {
            append(packageName)
            for (container in containers.asReversed() + local) {
                val isFunction = container.kind == NodeKind.FUNCTION || container.kind == NodeKind.CONSTRUCTOR
                if (isNotEmpty() || isFunction) append(if (isFunction) '#' else '.')
                append(container.simpleName)
            }
        }
    }

    private fun reference(symbol: SymbolReference, containers: List<Declaration?>): String {
        containers.forEachIndexed { index, container ->
            val position = container?.let { parameterIndex(it, symbol) } ?: -1
            if (position >= 0) return "$index:$position"
        }
        return "?"
    }

    private fun parameterIndex(container: Declaration, symbol: SymbolReference): Int {
        if (container.kind != NodeKind.CLASS && container.kind != NodeKind.FUNCTION) return -1
        var index = 0
        container.tree.forEachChild(container.node, Slot.TYPE_PARAMETERS) { parameter ->
            if (container.tree[parameter, Slot.SYMBOL] == symbol.code) return index
            index++
        }
        return -1
    }

    private fun enclosing(declaration: Declaration): List<Declaration> = buildList {
        val tree = IrTree(64)
        var signature = declaration.symbol.signature
        if (declaration.isSynthetic) return@buildList
        while (true) {
            val node = declaration.source.file.signature(signature, IrDecoder(tree))
            if (tree.kind(node) != NodeKind.FILE_LOCAL_SIGNATURE) break
            signature = tree[node, Slot.CONTAINER]
            KINDS.firstNotNullOfOrNull { resolver.find(declaration.scope, SymbolReference.of(it, signature)) }?.let(::add)
        }
        generateSequence((lastOrNull() ?: declaration).owner) { it.owner }.forEach(::add)
    }

    private companion object {
        val OWNER_PARAMETER = Regex("""\b1:(\d+)(\??)""")
        val KINDS = listOf(SymbolKind.FUNCTION, SymbolKind.CLASS)
    }
}
