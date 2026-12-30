package gg.sona.sora.mir

object KnownTypes {
    fun erase(function: MirFunction) {
        if ((0..<function.heads.size).none { function.op(it) == MirOp.KNOWN }) return
        for (instruction in 0..<function.heads.size) {
            val op = function.op(instruction)
            when {
                op == MirOp.KNOWN -> Unit
                op == MirOp.RET -> replace(function, function.first, instruction)
                op == MirOp.PHI -> repeat(function.second[instruction]) { replace(function, function.extra, function.first[instruction] + it * 2 + 1) }
                else -> {
                    if (op.operandCount > 0) replace(function, function.first, instruction)
                    if (op.operandCount > 1) replace(function, function.second, instruction)
                    if (op.operandCount > 2) replace(function, function.third, instruction)
                    if (op.takesList) repeat(function.third[instruction]) { replace(function, function.extra, function.second[instruction] + it) }
                }
            }
        }
    }

    private fun replace(function: MirFunction, operands: IntBuffer, position: Int) {
        var value = operands[position]
        while (value != MirFunction.NO_VALUE && function.op(value) == MirOp.KNOWN) value = function.first[value]
        operands[position] = value
    }
}
