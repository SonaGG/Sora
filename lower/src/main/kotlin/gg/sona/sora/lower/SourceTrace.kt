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
    private val names = arrayListOf(lines.path to name)
    private var scope = table.scope(symbols.indexOf(name), symbols.indexOf(lines.path), target.location)

    fun declare(name: String, offset: Int, isHidden: Boolean = false) {
        names[names.lastIndex] = lines.path to name
        table.declare(scope, symbols.indexOf(name), if (offset >= 0) lines.line(offset) else 0, isHidden)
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
        val inner = if (symbol == IrTree.NONE) "${enclosing(lines.path)}.${TraceName.ANONYMOUS}" else TraceName.of(source.name(SymbolReference(symbol)))
        names.add(lines.path to inner)
        scope = table.scope(symbols.indexOf(inner), symbols.indexOf(lines.path), target.location)
        declare(inner, tree[block, Slot.INLINED_START_OFFSET])
        return action().also {
            lines = outerLines
            scope = outerScope
            names.removeLast()
        }
    }

    private fun enclosing(path: String): String = (names.firstOrNull { it.first == path } ?: names.last()).second
}
