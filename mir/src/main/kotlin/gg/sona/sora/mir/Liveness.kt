package gg.sona.sora.mir

import java.util.BitSet

class Liveness(private val flow: ControlFlow) {
    private val function = flow.function
    private val needed = BitSet(function.heads.size)
    private val numbers = IntArray(function.heads.size) { UNNUMBERED }
    private val values = IntBuffer()
    private val entries: Array<BitSet>

    init {
        findNeeded()
        numberShared()
        entries = Array(flow.blockCount) { BitSet(values.size) }
        solve()
    }

    fun isNeeded(value: Int): Boolean = needed[value]

    fun isLiveAtEntry(value: Int, block: Int): Boolean = numbers[value] != UNNUMBERED && entries[block][numbers[value]]

    fun atEntry(block: Int): List<Int> = buildList {
        val live = entries[block]
        var number = live.nextSetBit(0)
        while (number >= 0) {
            add(values[number])
            number = live.nextSetBit(number + 1)
        }
    }

    private fun findNeeded() {
        val pending = IntBuffer(64)
        for (block in 0..<flow.blockCount) {
            for (instruction in flow.start(block)..<flow.end(block)) if (function.op(instruction).hasEffect) need(instruction, pending)
        }
        var next = 0
        while (next < pending.size) function.forEachOperand(pending[next++]) { need(it, pending) }
    }

    private fun need(value: Int, pending: IntBuffer) {
        if (needed[value]) return
        needed.set(value)
        pending.add(value)
    }

    private fun numberShared() = forEachUse { block, value, isAtEntry ->
        if (numbers[value] == UNNUMBERED && (isAtEntry || flow.block(value) != block)) numbers[value] = values.add(value)
    }

    private fun solve() {
        val used = Array(flow.blockCount) { BitSet(values.size) }
        val usedByJoins = Array(flow.blockCount) { BitSet(values.size) }
        val defined = Array(flow.blockCount) { BitSet(values.size) }
        forEachUse { block, value, isAtEntry -> if (numbers[value] != UNNUMBERED) (if (isAtEntry) usedByJoins else used)[block].set(numbers[value]) }
        for (number in 0..<values.size) {
            val block = flow.block(values[number])
            if (block == ControlFlow.NO_BLOCK) continue
            defined[block].set(number)
            used[block].clear(number)
        }
        val live = BitSet(values.size)
        do {
            var isChanged = false
            for (block in flow.blockCount - 1 downTo 0) {
                live.clear()
                live.or(usedByJoins[block])
                for (successor in flow.successors(block)) live.or(entries[successor])
                live.andNot(defined[block])
                live.or(used[block])
                if (live == entries[block]) continue
                entries[block].or(live)
                isChanged = true
            }
        } while (isChanged)
    }

    private inline fun forEachUse(action: (Int, Int, Boolean) -> Unit) {
        for (block in 0..<flow.blockCount) {
            for (instruction in flow.start(block)..<flow.end(block)) {
                if (!needed[instruction]) continue
                when (function.op(instruction)) {
                    MirOp.PHI -> repeat(function.second[instruction]) {
                        val slot = function.first[instruction] + it * 2
                        action(function.extra[slot], function.extra[slot + 1], true)
                    }
                    MirOp.RESUME -> action(flow.predecessors(block).single(), function.first[instruction], true)
                    else -> function.forEachOperand(instruction) { action(block, it, false) }
                }
            }
        }
    }

    private companion object {
        const val UNNUMBERED = -1
    }
}
