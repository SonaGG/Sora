package gg.sona.sora.mir

class FailingBlocks(private val flow: ControlFlow, private val countsCaught: Boolean = false) {
    private val isFailing = BooleanArray(flow.blockCount)

    init {
        val pending = ArrayDeque<Int>()
        for (block in 0..<flow.blockCount) if (flow.function.op(flow.terminator(block)) == MirOp.UNREACHABLE) pending.add(block)
        while (pending.isNotEmpty()) {
            val block = pending.removeLast()
            if (isFailing[block]) continue
            isFailing[block] = true
            flow.predecessors(block).filterTo(pending) { previous -> ends(previous) }
        }
    }

    private fun ends(block: Int): Boolean {
        val successors = flow.successors(block)
        val isCaught = countsCaught && flow.function.op(flow.terminator(block)).isInvoke
        return if (isCaught) isFailing[successors.first()] else successors.all { isFailing[it] }
    }

    operator fun contains(instruction: Int): Boolean = isFailing[flow.block(instruction)]
}
