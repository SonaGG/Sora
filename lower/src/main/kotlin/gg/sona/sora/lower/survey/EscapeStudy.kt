package gg.sona.sora.lower.survey

import gg.sona.sora.lower.ArrayType
import gg.sona.sora.lower.Constructions
import gg.sona.sora.lower.Leaks
import gg.sona.sora.lower.ProgramLowering
import gg.sona.sora.lower.ValueFlow
import gg.sona.sora.mir.FunctionFlag
import gg.sona.sora.mir.MirFunction
import gg.sona.sora.mir.MirOp

internal class EscapeStudy(private val program: ProgramLowering, constructions: Constructions, val dispatches: Map<Int, Map<Int, Int>>) {
    private val functions = program.module.functions
    val arrays = ArrayType.entries.mapNotNull { type -> program.arrays.allocatorOf(type)?.let { it to type } }.toMap()
    val leaks = Leaks()
    val values = ValueFlow(program, constructions::isMissing, leaks)
    val solver = EscapeSolver(functions, CallTargets(values, dispatches), { values.isReached(it) && it !in arrays }, ::isAllocator)
    private val placements = Placements(functions, solver, ::isAllocator)

    fun follow() {
        for (info in program.classes.instantiated) if (info.symbol != null || info.layout.elementSize != 0) leaks.add(info.typeInfo)
        values.run()
    }

    fun place() {
        solver.solve()
        placements.run(openFunctions()::contains)
    }

    fun placement(function: Int, instruction: Int): Placement? = placements.of(function, instruction)

    fun isAllocation(function: MirFunction, instruction: Int): Boolean {
        val op = function.op(instruction)
        return (op == MirOp.CALL || op == MirOp.INVOKE) && isAllocator(function.first[instruction])
    }

    fun isOpen(function: Int): Boolean = functions[function].flags and OPEN != 0

    private fun isAllocator(callee: Int): Boolean = callee == program.runtime.create || callee == program.runtime.allocate || callee in arrays

    private fun openFunctions(): Set<Int> {
        val result = functions.indices.filterTo(HashSet(), ::isOpen)
        for (function in functions) for (instruction in 0..<function.heads.size) {
            if (function.op(instruction) == MirOp.FUNCTION_ADDRESS) result.add(function.first[instruction])
        }
        return result
    }

    companion object {
        private val OPEN = FunctionFlag.EXPORTED.mask or FunctionFlag.CALLBACK.mask

        fun of(program: ProgramLowering): EscapeStudy {
            val selectors = program.dispatch.all
            val constructions = Constructions(program.module, program.fields, program.runtime, program.initialized, selectors)
            constructions.analyze()
            return EscapeStudy(program, constructions, selectors.associate { selector -> selector.index to selector.targets.mapKeys { it.key.typeInfo } })
        }
    }
}
