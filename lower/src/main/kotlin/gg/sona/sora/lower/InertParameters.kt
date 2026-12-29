package gg.sona.sora.lower

import gg.sona.sora.mir.MirFunction
import gg.sona.sora.mir.MirOp
import gg.sona.sora.mir.MirType

internal class InertParameters(private val functions: List<MirFunction>, private val isDispatch: (Int) -> Boolean) {
    private val known = arrayOfNulls<BooleanArray>(functions.size)
    private val read = arrayOfNulls<BooleanArray>(functions.size)

    fun isInert(function: Int, parameter: Int): Boolean = of(function)[parameter]

    fun isIgnored(function: Int, parameter: Int): Boolean = isInert(function, parameter) && !isRead(function, parameter)

    fun areInert(function: Int): Boolean {
        val types = functions[function].parameterTypes
        return types.indices.all { types[it] != MirType.REF || isInert(function, it) }
    }

    private fun isRead(index: Int, parameter: Int): Boolean = (read[index] ?: findRead(index))[parameter]

    private fun findRead(index: Int): BooleanArray {
        val function = functions[index]
        val result = BooleanArray(function.parameterTypes.size)
        read[index] = result
        for (instruction in 0..<function.heads.size) {
            val first = function.first[instruction]
            when (function.op(instruction)) {
                MirOp.OFFSET -> if (function.op(first) == MirOp.PARAM) result[function.first[first]] = true
                MirOp.CALL, MirOp.INVOKE -> repeat(function.third[instruction]) { position ->
                    val argument = function.extra[function.second[instruction] + position]
                    if (function.op(argument) == MirOp.PARAM && isRead(first, position)) result[function.first[argument]] = true
                }
                else -> Unit
            }
        }
        return result
    }

    private fun of(index: Int): BooleanArray = known[index] ?: run {
        val function = functions[index]
        val result = BooleanArray(function.parameterTypes.size)
        known[index] = result
        if (function.isDeclaration || isDispatch(index)) {
            if (function.name in ExternalEffects.HARMLESS) result.fill(true)
            return result
        }
        analyze(function).also { known[index] = it }
    }

    private fun analyze(function: MirFunction): BooleanArray {
        val result = BooleanArray(function.parameterTypes.size) { function.parameterTypes[it] == MirType.REF }
        if (true !in result) return result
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
                MirOp.CALL, MirOp.INVOKE -> repeat(function.third[instruction]) { argument ->
                    val origin = origins[function.extra[function.second[instruction] + argument]]
                    if (origin != NONE && result[origin] && !isInert(function.first[instruction], argument)) spoil(result, origin)
                }
                MirOp.PHI -> function.forEachOperand(instruction) { operand -> origins.getOrNull(operand)?.let { spoil(result, it) } }
                else -> function.forEachOperand(instruction) { spoil(result, origins[it]) }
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
