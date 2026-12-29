package gg.sona.sora.lower

import gg.sona.sora.mir.ControlFlow
import gg.sona.sora.mir.MirFunction

internal class LoopRanges(function: MirFunction) {
    private val flow = ControlFlow(function)
    private val ends = IntArray(flow.blockCount) { block -> flow.predecessors(block).filter { it >= block }.maxOrNull() ?: NONE }

    operator fun contains(instruction: Int): Boolean {
        val block = flow.block(instruction)
        return (0..block).any { ends[it] >= block }
    }

    private companion object {
        const val NONE = -1
    }
}
