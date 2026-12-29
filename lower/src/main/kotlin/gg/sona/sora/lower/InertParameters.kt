package gg.sona.sora.lower

import gg.sona.sora.mir.MirFunction
import gg.sona.sora.mir.MirOp
import gg.sona.sora.mir.MirType

internal class InertParameters(private val functions: List<MirFunction>) {
    private val known = HashMap<Int, BooleanArray>()

    fun isInert(function: Int, parameter: Int): Boolean = known.getOrPut(function) { of(functions[function]) }[parameter]

    private fun of(function: MirFunction): BooleanArray {
        val result = BooleanArray(function.parameterTypes.size)
        if (function.isDeclaration) return result
        for (index in result.indices) result[index] = function.parameterTypes[index] == MirType.REF
        val origins = IntArray(function.heads.size) { NONE }
        for (instruction in origins.indices) {
            when (function.op(instruction)) {
                MirOp.PARAM -> origins[instruction] = function.first[instruction]
                MirOp.OFFSET -> origins[instruction] = origins[function.first[instruction]]
                MirOp.ICMP -> Unit
                MirOp.LOAD -> if (isReference(function.type(instruction))) spoil(result, origins[function.first[instruction]])
                MirOp.STORE -> {
                    spoil(result, origins[function.second[instruction]])
                    if (isReference(function.type(function.second[instruction]))) spoil(result, origins[function.first[instruction]])
                }
                else -> function.forEachOperand(instruction) { if (it < instruction) spoil(result, origins[it]) }
            }
        }
        return result
    }

    private fun spoil(result: BooleanArray, parameter: Int) {
        if (parameter != NONE) result[parameter] = false
    }

    private fun isReference(type: MirType): Boolean = type == MirType.REF || type == MirType.NARROW

    private companion object {
        const val NONE = -1
    }
}
