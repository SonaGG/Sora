package gg.sona.sora.mir

class HarmlessCalls(private val module: MirModule) {
    private val results = HashMap<Int, Boolean>()

    operator fun contains(function: Int): Boolean = results[function] ?: run {
        results[function] = false
        val isHarmless = isHarmless(module.functions[function])
        results[function] = isHarmless
        isHarmless
    }

    private fun isHarmless(function: MirFunction): Boolean {
        if (function.isDeclaration || function.heads.size > LARGEST) return false
        return (0..<function.heads.size).all { instruction ->
            val op = function.op(instruction)
            when {
                op == MirOp.CALL -> function.first[instruction] in this
                op == MirOp.BR || op == MirOp.COND_BR -> isForward(function, instruction)
                else -> op == MirOp.RET || !op.hasEffect
            }
        }
    }

    private fun isForward(function: MirFunction, branch: Int): Boolean {
        val targets = if (function.op(branch) == MirOp.BR) intArrayOf(function.first[branch]) else intArrayOf(function.second[branch], function.third[branch])
        return targets.all { function.blockStarts[it] > branch }
    }

    private companion object {
        const val LARGEST = 40
    }
}
