package gg.sona.sora.mir

class LocalObjects(private val module: MirModule, private val table: ParameterTable, private val facts: ParameterFacts) {
    private val creators = HashMap<Int, Boolean>()
    private val confined = HashMap<Pair<Int, Int>, Boolean>()

    fun isLocal(function: Int, value: Int): Boolean = isCreated(module.functions[function], value) && isConfined(function, value)

    private fun isCreated(function: MirFunction, value: Int): Boolean =
        value != MirFunction.NO_VALUE && isDirectCall(function.op(value)) && isCreator(function.first[value])

    private fun isCreator(index: Int): Boolean = facts.isCreator(index) || creators[index] ?: run {
        creators[index] = false
        val function = module.functions[index]
        val isCreator = isSmall(function) && function.returnType == MirType.REF && (0..<function.heads.size).any {
            function.op(it) == MirOp.RET && isCreated(function, function.first[it])
        }
        creators[index] = isCreator
        isCreator
    }

    private fun isConfined(index: Int, value: Int): Boolean = confined[index to value] ?: run {
        confined[index to value] = false
        val function = module.functions[index]
        val isConfined = (0..<function.heads.size).all { isHarmless(function, it, value) }
        confined[index to value] = isConfined
        isConfined
    }

    private fun isHarmless(function: MirFunction, user: Int, value: Int): Boolean {
        val op = function.op(user)
        if (isDirectCall(op)) return isPassedSafely(function, user, value)
        if (op == MirOp.LOAD || op == MirOp.ICMP || op == MirOp.OFFSET) return true
        if (op == MirOp.STORE) return !uses(function, function.second[user], value)
        var isUsed = false
        function.forEachOperand(user) { isUsed = isUsed || uses(function, it, value) }
        return !isUsed
    }

    private fun isPassedSafely(function: MirFunction, call: Int, value: Int): Boolean {
        val callee = function.first[call]
        return (0..<function.third[call]).all { position ->
            val argument = function.extra[function.second[call] + position]
            when {
                !uses(function, argument, value) || facts.isBarrier(callee) -> true
                argument != value -> false
                table[callee, position]?.isPromoted == true -> true
                else -> isSmall(module.functions[callee]) && isConfined(callee, position)
            }
        }
    }

    private fun uses(function: MirFunction, operand: Int, value: Int): Boolean =
        operand == value || operand != MirFunction.NO_VALUE && function.op(operand) == MirOp.OFFSET && function.first[operand] == value

    private fun isDirectCall(op: MirOp): Boolean = op == MirOp.CALL || op == MirOp.INVOKE

    private fun isSmall(function: MirFunction): Boolean = !function.isDeclaration && function.heads.size <= LARGEST

    private companion object {
        const val LARGEST = 80
    }
}
