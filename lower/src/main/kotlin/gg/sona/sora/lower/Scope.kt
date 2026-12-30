package gg.sona.sora.lower

import gg.sona.sora.klib.IrTree
import gg.sona.sora.klib.Slot
import gg.sona.sora.klib.SymbolReference
import gg.sona.sora.mir.MirFunction

internal class Scope(
    val source: SourceFile,
    private val typeArguments: Map<Int, TypeArgument> = emptyMap(),
    private val target: MirFunction? = null,
    val caller: Scope? = null,
    val site: InlineSite? = null,
) {
    private val locals = HashMap<Int, Declaration>()
    private val inferred = HashMap<Int, TypeArgument>()
    val representations: MutableMap<Int, Representation>? = if (typeArguments.isEmpty()) null else HashMap()

    val unit: String get() = target?.origin ?: source.unit

    val root: Scope get() = caller?.root ?: this

    val identity: Long by lazy { if (target == null) 0 else Identity.of(target.name, target.origin, target.identity) }

    operator fun get(symbol: SymbolReference): Declaration? = if (locals.isEmpty()) null else locals[symbol.code]

    fun typeArgument(parameter: SymbolReference): TypeArgument? =
        typeArguments[parameter.code] ?: if (inferred.isEmpty()) null else inferred[parameter.code]

    fun bind(parameter: SymbolReference, argument: TypeArgument) {
        inferred[parameter.code] = argument
    }

    fun declare(tree: IrTree, node: Int): Declaration =
        locals[tree[node, Slot.SYMBOL]] ?: Declaration(this, tree, node, null, isLocalRoot = true).also(::register)

    private fun register(declaration: Declaration) {
        locals[declaration.symbol.code] = declaration
        declaration.members.forEach(::register)
    }
}
