package gg.sona.sora.mir

import java.util.BitSet

class ReachedBlocks(private val flow: ControlFlow) {
    private val function = flow.function
    private val reached = BitSet(flow.blockCount)

    init {
        val pending = IntBuffer()
        reach(0, pending)
        var next = 0
        while (next < pending.size) successors(pending[next++]).forEach { reach(it, pending) }
    }

    operator fun contains(block: Int): Boolean = reached[block]

    private fun reach(block: Int, pending: IntBuffer) {
        if (reached[block]) return
        reached.set(block)
        pending.add(block)
    }

    private fun successors(block: Int): IntArray {
        val terminator = flow.terminator(block)
        if (function.op(terminator) != MirOp.COND_BR) return flow.successors(block)
        val condition = function.first[terminator]
        if (function.op(condition) != MirOp.CONST) return flow.successors(block)
        return intArrayOf(if (function.first[condition] != 0) function.second[terminator] else function.third[terminator])
    }
}
