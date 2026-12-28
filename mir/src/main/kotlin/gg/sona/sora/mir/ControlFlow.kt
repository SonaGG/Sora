package gg.sona.sora.mir

class ControlFlow(val function: MirFunction) {
    val blockCount: Int = function.blockStarts.size
    private val owners = IntArray(function.heads.size) { NO_BLOCK }
    private val successors = Array(blockCount) { successorsOf(it) }
    private val predecessors = Array(blockCount) { ArrayList<Int>() }

    init {
        for (block in 0..<blockCount) {
            for (instruction in start(block)..<end(block)) owners[instruction] = block
            for (successor in successors[block]) predecessors[successor].add(block)
        }
    }

    fun start(block: Int): Int = function.blockStarts[block]

    fun end(block: Int): Int = if (block + 1 < blockCount) function.blockStarts[block + 1] else function.heads.size

    fun terminator(block: Int): Int = end(block) - 1

    fun block(instruction: Int): Int = owners[instruction]

    fun successors(block: Int): IntArray = successors[block]

    fun predecessors(block: Int): List<Int> = predecessors[block]

    fun reachable(roots: Iterable<Int>, isCut: (Int) -> Boolean = { false }): BooleanArray {
        val result = BooleanArray(blockCount)
        val pending = ArrayDeque<Int>()
        roots.forEach { root ->
            if (!result[root]) pending.add(root)
            result[root] = true
        }
        while (pending.isNotEmpty()) {
            for (successor in successors[pending.removeLast()]) {
                if (result[successor] || isCut(successor)) continue
                result[successor] = true
                pending.add(successor)
            }
        }
        return result
    }

    private fun successorsOf(block: Int): IntArray {
        val instruction = terminator(block)
        val first = function.first[instruction]
        val second = function.second[instruction]
        val third = function.third[instruction]
        return when (function.op(instruction)) {
            MirOp.BR -> intArrayOf(first)
            MirOp.COND_BR -> if (second == third) intArrayOf(second) else intArrayOf(second, third)
            MirOp.SWITCH -> (listOf(function.extra[second]) + List(third) { function.extra[second + 2 + it * 2] }).distinct().toIntArray()
            MirOp.INVOKE, MirOp.INVOKE_INDIRECT -> intArrayOf(function.extra[second + third], function.extra[second + third + 1])
            else -> IntArray(0)
        }
    }

    companion object {
        const val NO_BLOCK = -1
    }
}
