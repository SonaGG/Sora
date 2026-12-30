package gg.sona.sora.lower

import gg.sona.sora.klib.IrTree
import gg.sona.sora.klib.NodeKind
import gg.sona.sora.klib.Slot
import gg.sona.sora.klib.SymbolKind
import gg.sona.sora.klib.SymbolReference

internal class NativeOwners(private val resolver: Resolver, private val types: TypeMapper) {
    private val known = HashMap<Declaration, Boolean>()

    fun contains(scope: Scope, type: Int): Boolean {
        if (type <= IrTree.NONE) return false
        val source = scope.source
        source.owners[type]?.let { return it }
        val (tree, node) = source.type(type)
        if (tree.kind(node) != NodeKind.SIMPLE_TYPE) return false
        val symbol = SymbolReference(tree[node, Slot.SYMBOL])
        if (symbol.kind != SymbolKind.CLASS) return scope.typeArgument(symbol)?.let { contains(it.scope, it.type) } == true
        val isOwner = source.name(symbol) in CLEANERS || resolver.declared(scope, symbol)?.let(::isOwner) == true
        source.owners[type] = isOwner
        return isOwner
    }

    fun isBarrier(function: Declaration): Boolean = function.name == BARRIER

    private fun isOwner(type: Declaration): Boolean = known.getOrPut(type) {
        type.fields.any { types.className(it.scope, it[Slot.TYPE]) in CLEANERS } || superclass(type)?.let(::isOwner) == true
    }

    private fun superclass(type: Declaration): Declaration? = try {
        resolver.superclass(type)
    } catch (_: UnresolvedSymbolException) {
        null
    }

    private companion object {
        const val BARRIER = "org.jetbrains.skia.impl/reachabilityBarrier"
        val CLEANERS = setOf("kotlin.native.ref/Cleaner", "kotlin.native.ref/CleanerImpl", "kotlin.native.internal/Cleaner")
    }
}
