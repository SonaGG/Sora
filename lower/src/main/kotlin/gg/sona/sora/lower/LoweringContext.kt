package gg.sona.sora.lower

import gg.sona.sora.klib.IrDecoder
import gg.sona.sora.klib.IrTree
import gg.sona.sora.klib.NodeKind
import gg.sona.sora.klib.Slot
import gg.sona.sora.klib.SymbolReference

internal class LoweringContext(val program: ProgramLowering, val scope: Scope, val emission: Emission) {
    val tree = IrTree()
    var container: Declaration? = null
    private val declarations = LocalDeclarations(scope, tree)
    val builder = emission.builder
    val heap = emission.heap
    val flow = emission.flow
    val regions = emission.regions
    val source: SourceFile get() = scope.source

    fun reference(symbol: Int) = SymbolReference(symbol)

    fun symbol(node: Int) = reference(tree[node, Slot.SYMBOL])

    fun resolve(node: Int): Declaration {
        val symbol = symbol(node)
        declarations.declareFor(symbol)
        return program.resolver.resolve(scope, symbol)
    }

    fun statements(owner: Declaration): Int =
        declarations.add(source.file.statementBody(owner[Slot.BODY], owner[Slot.START_OFFSET], IrDecoder(tree)))

    fun initializer(owner: Declaration, node: Int = owner.node): Int {
        val body = source.file.expressionBody(owner.tree[node, Slot.INITIALIZER], owner.tree[node, Slot.START_OFFSET], IrDecoder(tree))
        if (owner.tree.kind(node) == NodeKind.VALUE_PARAMETER) program.sharedVariables.find(source, tree, body)
        return declarations.add(body)
    }

    fun children(node: Int, slot: Int): List<Int> = buildList { tree.forEachChild(node, slot, ::add) }
}
