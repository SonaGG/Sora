package gg.sona.sora.lower

import gg.sona.sora.klib.IrTree
import gg.sona.sora.klib.Slot
import gg.sona.sora.klib.SymbolReference
import gg.sona.sora.mir.MirFunction

internal class Scope(
    val source: SourceFile,
    private val typeArguments: Map<Int, TypeArgument> = emptyMap(),
    private val site: MirFunction? = null,
) {
    private val locals = HashMap<Int, Declaration>()
    val representations: MutableMap<Int, Representation>? = if (typeArguments.isEmpty()) null else HashMap()

    val unit: String get() = site?.origin ?: source.unit

    val identity: Long by lazy { if (site == null) 0 else Identity.of(site.name, site.origin, site.identity) }

    operator fun get(symbol: SymbolReference): Declaration? = if (locals.isEmpty()) null else locals[symbol.code]

    fun typeArgument(parameter: SymbolReference): TypeArgument? = typeArguments[parameter.code]

    fun declare(tree: IrTree, node: Int): Declaration =
        locals[tree[node, Slot.SYMBOL]] ?: Declaration(this, tree, node, null, isLocalRoot = true).also(::register)

    private fun register(declaration: Declaration) {
        locals[declaration.symbol.code] = declaration
        declaration.members.forEach(::register)
    }
}
