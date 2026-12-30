package gg.sona.sora.lower.flattening

import gg.sona.sora.lower.RuntimeSymbols
import gg.sona.sora.mir.ControlFlow
import gg.sona.sora.mir.MemoryFlag
import gg.sona.sora.mir.MirOp
import gg.sona.sora.mir.MirType

internal class RedundantBarriers(private val flow: ControlFlow, private val layouts: FlatLayouts, private val runtime: RuntimeSymbols) {
    private val function = flow.function

    fun find(): Set<Int> {
        val result = HashSet<Int>()
        for (instruction in 0..<function.heads.size) {
            if (function.op(instruction) == MirOp.STORE && storesNumbers(instruction)) checkBefore(instruction)?.let(result::add)
        }
        return result
    }

    private fun checkBefore(store: Int): Int? {
        val holder = function.first[function.first[store]]
        val block = flow.block(store)
        val branch = flow.predecessors(block).map(flow::terminator).singleOrNull { function.op(it) == MirOp.COND_BR && function.second[it] == block } ?: return null
        if (!logs(function.third[branch], block, holder) || !isCheckOf(function.first[branch], holder)) return null
        val stores = (flow.start(block)..<flow.end(block)).filter { function.op(it) == MirOp.STORE && function.type(function.second[it]) == MirType.NARROW }
        return function.first[branch].takeIf { stores.all(::storesNumbers) }
    }

    private fun storesNumbers(store: Int): Boolean =
        layouts.field(FlatFields.fieldAt(function, function.first[store]))?.let { field -> field.slot.parts.none { it.representation.isReference } } == true

    private fun logs(log: Int, next: Int, holder: Int): Boolean {
        val calls = (flow.start(log)..<flow.end(log)).filter { function.op(it).hasEffect }
        if (calls.size != 2 || flow.predecessors(log).size != 1 || !flow.successors(log).contentEquals(intArrayOf(next))) return false
        val call = calls.first()
        return function.op(call) == MirOp.CALL && function.first[call] == runtime.remember && function.extra[function.second[call]] == holder
    }

    private fun isCheckOf(comparison: Int, holder: Int): Boolean {
        val masked = function.first[comparison]
        if (function.op(comparison) != MirOp.ICMP || function.op(masked) != MirOp.AND) return false
        val state = function.first[masked]
        val address = function.first[state]
        val isState = function.op(state) == MirOp.LOAD && function.detail(state) and MemoryFlag.RELAXED.mask != 0 && function.op(address) == MirOp.OFFSET
        return isState && function.first[address] == holder
    }
}
