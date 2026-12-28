package gg.sona.sora.lower

import gg.sona.sora.klib.IrTree
import gg.sona.sora.klib.Slot
import gg.sona.sora.klib.SymbolReference
import gg.sona.sora.mir.MirFunction
import gg.sona.sora.mir.SourceTable
import gg.sona.sora.mir.SymbolTable

internal class SourceTrace(
    private val target: MirFunction,
    private val table: SourceTable,
    private val symbols: SymbolTable,
    private val source: SourceFile,
    name: String,
) {
    private var lines = source.lines
    private var scope = table.scope(symbols.indexOf(name), symbols.indexOf(lines.path), target.location)

    fun declare(offset: Int) {
        if (offset >= 0) table.declare(scope, lines.line(offset))
        enter(offset)
    }

    fun enter(offset: Int) {
        if (offset >= 0) target.location = table.position(scope, lines.line(offset), lines.column(offset))
    }

    fun <T> inlined(tree: IrTree, block: Int, action: () -> T): T {
        val outerLines = lines
        val outerScope = scope
        val symbol = tree[block, Slot.SYMBOL]
        lines = LineTable.of(source.file, tree, block)
        val name = if (symbol == IrTree.NONE) symbols.indexOf(lines.path) else symbols.indexOf(source.name(SymbolReference(symbol)))
        scope = table.scope(name, symbols.indexOf(lines.path), target.location)
        declare(tree[block, Slot.INLINED_START_OFFSET])
        return action().also {
            lines = outerLines
            scope = outerScope
        }
    }
}
