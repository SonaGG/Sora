package gg.sona.sora.lower

import gg.sona.sora.klib.IrTree
import gg.sona.sora.klib.Slot
import gg.sona.sora.klib.SymbolReference
import gg.sona.sora.mir.MirBuilder
import gg.sona.sora.mir.MirFunction

internal class LoweringContext(val program: ProgramLowering, val scope: Scope, target: MirFunction) {
    val tree = IrTree()
    val builder = MirBuilder(target)
    val heap = HeapEmitter(builder, program.runtime)
    val flow = Flow(builder, heap)
    val source: SourceFile get() = scope.source

    fun reference(symbol: Int) = SymbolReference(symbol)

    fun symbol(node: Int) = reference(tree[node, Slot.SYMBOL])

    fun resolve(node: Int): Declaration = program.resolver.resolve(scope, symbol(node))

    fun children(node: Int, slot: Int): List<Int> = buildList { tree.forEachChild(node, slot, ::add) }
}
