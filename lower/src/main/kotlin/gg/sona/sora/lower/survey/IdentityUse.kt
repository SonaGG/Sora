package gg.sona.sora.lower.survey

import gg.sona.sora.lower.NativeBodies
import gg.sona.sora.lower.ProgramLowering
import gg.sona.sora.lower.ValueFlow
import gg.sona.sora.mir.MirFunction
import gg.sona.sora.mir.MirOp
import gg.sona.sora.mir.MirType

internal class IdentityUse(
    private val program: ProgramLowering,
    private val values: ValueFlow,
    private val dispatches: Map<Int, Map<Int, Int>>,
    private val leaked: Set<Int>,
    private val comparisons: ComparedTypes,
) {
    private val module = program.module
    private val observed = HashSet<Int>()
    private val receivers = HashMap<Int, HashSet<Int>>()

    operator fun contains(type: Int): Boolean = type in observed

    fun run() {
        for (targets in dispatches.values) for ((type, target) in targets) receivers.getOrPut(target, ::HashSet).add(type)
        for ((index, function) in module.functions.withIndex()) if (!function.isDeclaration && index !in dispatches && values.isReached(index)) read(index, function)
    }

    private fun read(index: Int, function: MirFunction) {
        val name = function.name
        if (name.startsWith(REFERENCES)) for (parameter in function.parameterTypes.indices) if (function.parameterTypes[parameter] == MirType.REF) observe(index, function, parameter)
        for (instruction in 0..<function.heads.size) when (function.op(instruction)) {
            MirOp.ICMP -> if (!name.endsWith(EQUALS)) compare(index, function, function.first[instruction], function.second[instruction], function.third[instruction])
            MirOp.COMPARE_EXCHANGE -> compare(index, function, function.second[instruction], function.second[instruction], 0)
            MirOp.CALL, MirOp.INVOKE -> call(index, function, instruction)
            else -> Unit
        }
    }

    private fun compare(index: Int, function: MirFunction, left: Int, right: Int, comparison: Int) {
        if (function.type(left) != MirType.REF || function.op(left) == MirOp.NULL || function.op(right) == MirOp.NULL) return
        observed.addAll(comparisons.restrict(program, comparison, possible(index, function, left).intersect(possible(index, function, right))))
    }

    private fun call(index: Int, function: MirFunction, call: Int) {
        val callee = function.first[call]
        val targets = dispatches[callee]
        if (targets == null && !isIdentifying(callee)) return
        val receiver = function.extra[function.second[call]]
        val types = possible(index, function, receiver)
        if (targets == null) observed.addAll(types) else types.filterTo(observed) { type -> targets[type]?.let(::isIdentifying) == true }
    }

    private fun isIdentifying(function: Int): Boolean = module.functions[function].name.let { it == DEFAULT_EQUALS || it == NativeBodies.DEFAULT_TO_STRING || RuntimeEffects.isIdentifying(it) }

    private fun observe(index: Int, function: MirFunction, value: Int) {
        observed.addAll(possible(index, function, value))
    }

    private fun possible(index: Int, function: MirFunction, value: Int): Set<Int> {
        val types = values.types(index, value)
        if (!types.isUnknown) return types.toList().toSet()
        val own = if (function.op(value) == MirOp.PARAM && function.first[value] == 0) receivers[index] else null
        return if (own == null) leaked else leaked.intersect(own)
    }

    companion object {
        private const val REFERENCES = "kotlin.native.ref/"
        private const val EQUALS = ".equals"
        const val DEFAULT_EQUALS = "kotlin/Any.equals"
    }
}
