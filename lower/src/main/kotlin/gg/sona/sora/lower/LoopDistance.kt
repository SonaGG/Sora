package gg.sona.sora.lower

import gg.sona.sora.mir.MirModule
import gg.sona.sora.mir.MirOp

internal class LoopDistance(module: MirModule, private val targets: Map<Int, Map<Int, Int>>) {
    private val near = BooleanArray(module.functions.size)

    init {
        val called = ArrayList<Int>()
        module.functions.forEachIndexed { index, function ->
            if (function.isDeclaration || index in targets) return@forEachIndexed
            val loops by lazy(LazyThreadSafetyMode.NONE) { LoopRanges(function) }
            for (instruction in 0..<function.heads.size) {
                val op = function.op(instruction)
                if ((op == MirOp.CALL || op == MirOp.INVOKE) && instruction in loops) reach(function.first[instruction], called)
            }
        }
        for (caller in called) {
            val function = module.functions[caller]
            for (instruction in 0..<function.heads.size) {
                val op = function.op(instruction)
                if (op == MirOp.CALL || op == MirOp.INVOKE) reach(function.first[instruction], null)
            }
        }
    }

    fun isNear(function: Int): Boolean = near[function]

    private fun reach(callee: Int, called: MutableList<Int>?) {
        for (function in targets[callee]?.values ?: listOf(callee)) {
            if (near[function]) continue
            near[function] = true
            called?.add(function)
        }
    }
}
