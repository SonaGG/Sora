package gg.sona.sora.lower.manual

import gg.sona.sora.mir.FunctionFlag
import gg.sona.sora.mir.MirFunction
import gg.sona.sora.mir.MirModule
import gg.sona.sora.mir.MirOp

internal class TemporaryObjects(private val module: MirModule, private val checked: Set<Int>, private val create: Int) {
    private val forced = LinkedHashSet<Int>()
    private val followed = HashSet<Pair<Int, Int>>()
    private val pending = ArrayDeque<Pair<Int, Int>>()
    private val callers = HashMap<Int, ArrayList<Pair<Int, Int>>>()

    fun inline() {
        for (index in checked) {
            val function = module.functions[index]
            for (instruction in 0..<function.heads.size) {
                if (!isCall(function, instruction)) continue
                val callee = function.first[instruction]
                if (callee != create) callers.getOrPut(callee) { ArrayList() }.add(index to instruction)
                else if (function.second[function.extra[function.second[instruction] + 1]] >= 0) follow(index, instruction)
            }
        }
        while (pending.isNotEmpty()) pending.removeFirst().let { (index, value) -> trace(index, value) }
        for (index in forced) if (!reachesItself(index)) module.functions[index].add(FunctionFlag.ALWAYS_INLINE)
    }

    private fun follow(index: Int, value: Int) {
        if (followed.add(index to value)) pending.addLast(index to value)
    }

    private fun trace(index: Int, value: Int) {
        val function = module.functions[index]
        for (instruction in 0..<function.heads.size) {
            if (function.op(instruction) == MirOp.RET && function.first[instruction] == value) {
                if (force(index)) callers[index]?.forEach { (caller, call) -> follow(caller, call) }
            } else if (isCall(function, instruction)) {
                val callee = function.first[instruction]
                for (position in 0..<function.third[instruction]) {
                    if (function.extra[function.second[instruction] + position] == value && force(callee)) follow(callee, position)
                }
            }
        }
    }

    private fun force(index: Int): Boolean {
        val function = module.functions[index]
        if (index !in checked || function.isDeclaration || function.flags and FunctionFlag.NO_INLINE.mask != 0) return false
        forced += index
        return true
    }

    private fun reachesItself(start: Int): Boolean {
        val seen = HashSet<Int>()
        val open = ArrayDeque(listOf(start))
        while (open.isNotEmpty()) {
            val function = module.functions[open.removeFirst()]
            for (instruction in 0..<function.heads.size) {
                if (!isCall(function, instruction)) continue
                val callee = function.first[instruction]
                if (callee == start) return true
                if ((callee in forced || module.functions[callee].isForced) && seen.add(callee)) open.addLast(callee)
            }
        }
        return false
    }

    private fun isCall(function: MirFunction, instruction: Int): Boolean = function.op(instruction) == MirOp.CALL || function.op(instruction) == MirOp.INVOKE
}
