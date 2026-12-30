package gg.sona.sora.lower

import gg.sona.sora.mir.MirFunction
import gg.sona.sora.mir.MirModule
import gg.sona.sora.mir.SourceTable

internal class SourceFrames(private val module: MirModule) {
    private val symbols by lazy(LazyThreadSafetyMode.NONE) { module.symbols.names.toList() }

    fun at(function: MirFunction, instruction: Int): List<SourceFrame> {
        val table = function.sources ?: return emptyList()
        return buildList {
            var position = function.locations[instruction]
            while (true) {
                val scope = table.positions[position * SourceTable.POSITION_WORDS]
                val words = scope * SourceTable.SCOPE_WORDS
                val known = table.positions[position * SourceTable.POSITION_WORDS + 1]
                val line = if (known == 0 && scope == 0) table.scopes[SourceTable.LINE_WORD] else known
                val column = table.positions[position * SourceTable.POSITION_WORDS + 2]
                if (line > 0) add(SourceFrame(symbols[table.scopes[words]], symbols[table.scopes[words + 1]], line, column))
                if (scope == 0) break
                position = table.scopes[words + SourceTable.CALL_WORD]
            }
        }
    }
}
