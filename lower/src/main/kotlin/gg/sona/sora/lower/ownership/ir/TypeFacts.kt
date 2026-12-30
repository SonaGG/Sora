package gg.sona.sora.lower.ownership.ir

import gg.sona.sora.klib.IrTree
import gg.sona.sora.klib.NodeKind
import gg.sona.sora.klib.Nullability
import gg.sona.sora.klib.Slot
import gg.sona.sora.klib.SymbolKind
import gg.sona.sora.klib.SymbolReference
import gg.sona.sora.lower.Annotations
import gg.sona.sora.lower.Declaration
import gg.sona.sora.lower.FunctionInterfaces
import gg.sona.sora.lower.Resolver
import gg.sona.sora.lower.Scope
import gg.sona.sora.lower.UnresolvedSymbolException
import gg.sona.sora.lower.ownership.Ownership
import gg.sona.sora.lower.ownership.ValueType

internal class TypeFacts(val resolver: Resolver) {
    private val ownerships = HashMap<Declaration, Ownership>()
    val threads = ThreadSafety(this)

    fun ownership(type: Declaration): Ownership = ownerships.getOrPut(type) {
        val marked = if (type.isSynthetic) emptyList() else resolver.ancestors(type)
        when {
            marked.any { Annotations.has(it, OwnershipNames.OWNED) } -> Ownership.OWNED
            marked.any { Annotations.has(it, OwnershipNames.BORROWED) } -> Ownership.VIEW
            else -> Ownership.NONE
        }
    }

    fun resolve(scope: Scope, symbol: SymbolReference): Declaration? = try {
        resolver.resolve(scope, symbol)
    } catch (_: UnresolvedSymbolException) {
        null
    }

    fun classOf(scope: Scope, type: Int): Declaration? {
        if (type < 0) return null
        val (tree, node) = scope.source.type(type)
        if (tree.kind(node) == NodeKind.DEFINITELY_NOT_NULL_TYPE) return classOf(scope, tree.element(tree[node, Slot.INTERSECTED_TYPES], 0))
        if (tree.kind(node) != NodeKind.SIMPLE_TYPE) return null
        val symbol = SymbolReference(tree[node, Slot.SYMBOL])
        if (symbol.kind == SymbolKind.CLASS) return resolve(scope, symbol)
        scope.typeArgument(symbol)?.let { return classOf(it.scope, it.type) }
        return scope.source.bound(symbol)?.let { classOf(scope, it) }
    }

    fun name(scope: Scope, type: Int): String {
        if (type < 0) return "kotlin/Any"
        val (tree, node) = scope.source.type(type)
        if (tree.kind(node) != NodeKind.SIMPLE_TYPE) return "kotlin/Any"
        val symbol = SymbolReference(tree[node, Slot.SYMBOL])
        if (symbol.kind != SymbolKind.CLASS) return scope.typeArgument(symbol)?.let { name(it.scope, it.type) } ?: "a type parameter"
        return classOf(scope, type)?.name ?: scope.source.name(symbol)
    }

    fun of(scope: Scope, type: Int): ValueType {
        val declaration = classOf(scope, type)
        return ValueType(
            name(scope, type).substringBefore('#').replace('/', '.'),
            declaration?.let(::ownership) ?: Ownership.NONE,
            isNullable(scope, type),
            { threads.obstacle(scope, type, OwnershipNames.SEND) },
            { threads.obstacle(scope, type, OwnershipNames.SYNC) },
            { threads.obstacle(scope, type, ThreadSafety.READING) },
            { threads.isReadableArray(scope, type) },
        )
    }

    fun ofClass(type: Declaration): ValueType = ValueType(
        type.name.substringBefore('#').replace('/', '.'),
        ownership(type),
        isNullable = false,
        { threads.ofClass(type, OwnershipNames.SEND) },
        { threads.ofClass(type, OwnershipNames.SYNC) },
    )

    fun isParameter(scope: Scope, type: Int): Boolean {
        if (type < 0) return false
        val (tree, node) = scope.source.type(type)
        return tree.kind(node) == NodeKind.SIMPLE_TYPE && SymbolReference(tree[node, Slot.SYMBOL]).kind != SymbolKind.CLASS
    }

    fun isFunction(scope: Scope, type: Int): Boolean = FunctionInterfaces.isInterface(name(scope, type)) || classOf(scope, type)?.classFlags?.isFunctional == true

    fun isNothing(scope: Scope, type: Int): Boolean = type >= 0 && !isNullable(scope, type) && name(scope, type) == "kotlin/Nothing"

    private fun isNullable(scope: Scope, type: Int): Boolean {
        if (type < 0) return true
        val (tree, node) = scope.source.type(type)
        if (tree.kind(node) != NodeKind.SIMPLE_TYPE) return false
        if (tree[node, Slot.NULLABILITY] == Nullability.MARKED_NULLABLE.ordinal) return true
        val symbol = SymbolReference(tree[node, Slot.SYMBOL])
        if (symbol.kind == SymbolKind.CLASS || tree[node, Slot.NULLABILITY] == Nullability.DEFINITELY_NOT_NULL.ordinal) return false
        return scope.typeArgument(symbol)?.let { isNullable(it.scope, it.type) } ?: true
    }

    fun projections(scope: Scope, type: Int): List<Int> {
        val (tree, node) = scope.source.type(type)
        val block = tree[node, Slot.TYPE_PROJECTIONS]
        return if (block == IrTree.NONE) emptyList() else List(tree.count(block)) { tree.element(block, it) }
    }
}
