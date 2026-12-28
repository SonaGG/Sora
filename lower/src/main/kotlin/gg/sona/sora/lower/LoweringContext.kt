package gg.sona.sora.lower

import gg.sona.sora.klib.IrTree
import gg.sona.sora.klib.Slot
import gg.sona.sora.klib.SymbolReference

internal class LoweringContext(val program: ProgramLowering, val scope: Scope, val emission: Emission) {
    val tree = IrTree()
    val builder = emission.builder
    val heap = emission.heap
    val flow = emission.flow
    val regions = emission.regions
    val source: SourceFile get() = scope.source

    fun reference(symbol: Int) = SymbolReference(symbol)

    fun symbol(node: Int) = reference(tree[node, Slot.SYMBOL])

    fun resolve(node: Int): Declaration = program.resolver.resolve(scope, symbol(node))

    fun children(node: Int, slot: Int): List<Int> = buildList { tree.forEachChild(node, slot, ::add) }
}
