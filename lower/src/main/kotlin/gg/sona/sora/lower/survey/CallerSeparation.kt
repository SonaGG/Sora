package gg.sona.sora.lower.survey

import gg.sona.sora.lower.ProgramLowering
import gg.sona.sora.mir.MirFunction
import gg.sona.sora.mir.MirOp

internal class CallerSeparation(private val program: ProgramLowering) {
    private val module = program.module
    var remaining = module.functions.sumOf { it.heads.size } / GROWTH
        private set

    private val callers = HashMap<MirFunction, MirFunction>()

    var copies = 0
        private set

    fun describe(function: MirFunction): String =
        generateSequence(function, callers::get).take(SHOWN_CALLERS).joinToString(" < ") { it.name }

    fun run() {
        repeat(ROUNDS) {
            val before = copies
            separate(EscapeStudy.of(program))
            if (copies == before) return
        }
    }

    private fun separate(study: EscapeStudy) {
        study.follow()
        study.place()
        val calls = calls(study)
        val mixed = study.solver.analyzed.filterTo(HashSet()) { isSeparable(study, it) && isMixed(study, it) }
        val pending = ArrayDeque(mixed)
        while (pending.isNotEmpty()) {
            val only = calls[pending.removeFirst()]?.singleOrNull()?.first ?: continue
            if (isSeparable(study, only) && mixed.add(only)) pending.addLast(only)
        }
        for (callee in mixed.sortedWith(compareBy({ module.functions[it].heads.size }, { it }))) {
            val sites = calls[callee].orEmpty()
            for ((caller, call) in sites.drop(1)) copy(callee, module.functions[caller], call, module.functions[sites.first().first])
        }
    }

    private fun calls(study: EscapeStudy): Map<Int, List<Pair<Int, Int>>> {
        val result = HashMap<Int, ArrayList<Pair<Int, Int>>>()
        for (index in study.solver.analyzed) {
            if (index in study.dispatches) continue
            val function = module.functions[index]
            for (instruction in 0..<function.heads.size) {
                val op = function.op(instruction)
                val callee = function.first[instruction]
                if ((op == MirOp.CALL || op == MirOp.INVOKE) && callee != index) result.getOrPut(callee, ::ArrayList).add(index to instruction)
            }
        }
        return result
    }

    private fun isSeparable(study: EscapeStudy, index: Int): Boolean =
        index !in study.dispatches && index !in program.initialized && !study.isOpen(index) && module.functions[index].heads.size <= LARGEST

    private fun isMixed(study: EscapeStudy, index: Int): Boolean {
        val function = module.functions[index]
        return (0..<function.heads.size).any { instruction ->
            val outcomes = if (study.isAllocation(function, instruction)) study.placement(index, instruction)?.outcomes ?: 0 else 0
            outcomes.countOneBits() > 1
        }
    }

    private fun copy(callee: Int, caller: MirFunction, call: Int, firstCaller: MirFunction) {
        val source = module.functions[callee]
        if (remaining < source.heads.size) return
        remaining -= source.heads.size
        val copy = source.duplicate()
        val index = module.add(copy)
        callers[copy] = caller
        callers.putIfAbsent(source, firstCaller)
        program.identify(index, source.identity, source.origin, "caller", copies++)
        program.scopes[callee]?.let { program.scopes[index] = it }
        caller.redirect(call, index)
    }

    private companion object {
        const val ROUNDS = 10
        const val GROWTH = 5
        const val LARGEST = 150
        const val SHOWN_CALLERS = 5
    }
}
