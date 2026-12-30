package gg.sona.sora.lower

import gg.sona.sora.mir.MirFunction
import gg.sona.sora.mir.MirModule
import gg.sona.sora.mir.MirOp
import java.util.BitSet

internal class DispatchedParameters(private val module: MirModule, private val targets: Map<Int, Map<Int, Int>>) {
    private val functions = module.functions
    private val dispatched = Array(functions.size) { BitSet() }
    private val repeated = Array(functions.size) { BitSet() }
    private val passes = HashMap<Int, ArrayList<PassedParameter>>()

    init {
        val pending = ArrayDeque<Pair<Int, Int>>()
        functions.forEachIndexed { index, function -> if (!function.isDeclaration && index !in targets) scan(index, function, pending) }
        while (pending.isNotEmpty()) {
            val (function, parameter) = pending.removeFirst()
            for (pass in passes[function].orEmpty()) {
                if (pass.position == parameter) mark(pass.caller, pass.parameter, pass.isRepeated || repeated[function][parameter], pending)
            }
        }
    }

    fun isDispatched(function: Int, parameter: Int): Boolean = dispatched[function][parameter]

    fun isRepeated(function: Int, parameter: Int): Boolean = repeated[function][parameter]

    private fun mark(function: Int, parameter: Int, isRepeated: Boolean, pending: ArrayDeque<Pair<Int, Int>>) {
        if (dispatched[function][parameter] && (!isRepeated || repeated[function][parameter])) return
        dispatched[function].set(parameter)
        if (isRepeated) repeated[function].set(parameter)
        pending.addLast(function to parameter)
    }

    private fun scan(index: Int, function: MirFunction, pending: ArrayDeque<Pair<Int, Int>>) {
        val loops by lazy(LazyThreadSafetyMode.NONE) { LoopRanges(function) }
        for (instruction in 0..<function.heads.size) {
            val op = function.op(instruction)
            if (op != MirOp.CALL && op != MirOp.INVOKE) continue
            val callee = function.first[instruction]
            val selected = targets[callee]
            repeat(function.third[instruction]) { position ->
                val parameter = origin(function, function.extra[function.second[instruction] + position])
                when {
                    parameter == NONE -> Unit
                    selected == null -> passes.getOrPut(callee) { ArrayList() }.add(PassedParameter(position, index, parameter, instruction in loops))
                    position == 0 && selected.values.distinct().size > 1 -> mark(index, parameter, instruction in loops, pending)
                }
            }
        }
    }

    private fun origin(function: MirFunction, value: Int): Int {
        var current = value
        while (true) {
            current = when (function.op(current)) {
                MirOp.PARAM -> return function.first[current]
                MirOp.ENCODE, MirOp.DECODE, MirOp.KNOWN, MirOp.LOAD, MirOp.OFFSET -> function.first[current]
                else -> return NONE
            }
        }
    }

    private companion object {
        const val NONE = -1
    }
}
