package gg.sona.sora.lower

import gg.sona.sora.klib.IrTree
import gg.sona.sora.klib.NodeKind
import gg.sona.sora.klib.Slot
import gg.sona.sora.klib.SymbolKind
import gg.sona.sora.klib.SymbolReference
import gg.sona.sora.klib.TypeProjection

internal class TypeInference(private val scope: Scope, private val container: Declaration?) {
    fun bindNameless(target: Int, value: Int) {
        if (target < 0 || value < 0) return
        val parameters = parameters(scope, target)
        for ((index, parameter) in parameters.withIndex()) {
            if (parameter == null || scope.typeArgument(parameter) != null || !isNameless(parameter)) continue
            if (classOf(target) != classOf(value)) return
            argument(scope, value, index)?.let { scope.bind(parameter, it) }
        }
    }

    fun argument(tree: IrTree, node: Int, callee: Declaration, index: Int, isReified: Boolean): TypeArgument {
        val written = tree.element(tree[node, Slot.TYPE_ARGUMENTS], index)
        if (written != IrTree.NONE) return TypeArgument(scope, written, isReified, container)
        val wanted = callee.tree[callee.typeParameters[index], Slot.SYMBOL]
        var position = 0
        tree.forEachChild(node, Slot.ARGUMENTS) { value ->
            val parameters = callee.parameters.getOrNull(position++)?.let { parameters(callee.scope, callee.tree[it, Slot.TYPE]) }.orEmpty()
            val place = parameters.indexOfFirst { it?.code == wanted }
            if (place >= 0 && tree.kind(value) != NodeKind.MISSING) argument(scope, tree[value, Slot.TYPE], place)?.let { return it }
        }
        throw UnsupportedFeatureException("A call of ${callee.name} without its type argument")
    }

    private fun argument(scope: Scope, type: Int, index: Int): TypeArgument? {
        val (tree, node) = scope.source.type(type)
        if (tree.kind(node) != NodeKind.SIMPLE_TYPE) return null
        val symbol = SymbolReference(tree[node, Slot.SYMBOL])
        if (symbol.kind != SymbolKind.CLASS) return scope.typeArgument(symbol)?.let { argument(it.scope, it.type, index) }
        val projection = TypeProjection(tree.element(tree[node, Slot.TYPE_PROJECTIONS], index))
        return if (projection.isStar) null else TypeArgument(scope, projection.type, isReified = true, container)
    }

    private fun parameters(scope: Scope, type: Int): List<SymbolReference?> {
        val (tree, node) = scope.source.type(type)
        if (tree.kind(node) != NodeKind.SIMPLE_TYPE) return emptyList()
        val block = tree[node, Slot.TYPE_PROJECTIONS]
        return List(tree.count(block)) { index -> TypeProjection(tree.element(block, index)).takeUnless { it.isStar }?.let { symbolOf(scope, it.type) }?.takeIf { it.kind != SymbolKind.CLASS } }
    }

    private fun classOf(type: Int): String? = symbolOf(scope, type)?.let(scope.source::name)

    private fun symbolOf(scope: Scope, type: Int): SymbolReference? {
        val (tree, node) = scope.source.type(type)
        return if (tree.kind(node) == NodeKind.SIMPLE_TYPE) SymbolReference(tree[node, Slot.SYMBOL]) else null
    }

    private fun isNameless(parameter: SymbolReference): Boolean =
        scope.source.name(parameter).substringAfterLast('/').startsWith(SignatureName.PRIVATE_MARK)
}
