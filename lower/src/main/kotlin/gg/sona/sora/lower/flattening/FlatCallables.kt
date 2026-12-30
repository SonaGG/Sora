package gg.sona.sora.lower.flattening

import gg.sona.sora.lower.ProgramLowering
import gg.sona.sora.lower.ValueFlow
import gg.sona.sora.mir.FunctionFlag
import gg.sona.sora.mir.MirFunction
import gg.sona.sora.mir.MirOp
import gg.sona.sora.mir.MirType
import gg.sona.sora.mir.RelocationKind

internal class FlatCallables(
    private val program: ProgramLowering,
    private val values: ValueFlow,
    private val contents: FlatContents,
    private val nodes: FlatNodes,
    private val known: Int,
) {
    private val functions = program.module.functions
    private val fixed = HashSet<Int>()

    init {
        for (selector in program.dispatch.all) {
            fixed.add(selector.index)
            fixed.addAll(selector.targets.values)
        }
        for (global in program.module.globals) for (relocation in global.relocations) if (relocation.kind == RelocationKind.FUNCTION_32) fixed.add(relocation.target)
        for ((index, function) in functions.withIndex()) {
            if (index >= known || function.isDeclaration || function.flags and OPEN != 0 || function.copies.isNotEmpty() || !values.isReached(index)) fixed.add(index)
            for (instruction in 0..<function.heads.size) if (function.op(instruction) == MirOp.FUNCTION_ADDRESS) fixed.add(function.first[instruction])
        }
    }

    fun isFixed(function: Int): Boolean = function in fixed

    fun results(): Map<Int, ResultPlan> {
        val result = HashMap<Int, ResultPlan>()
        for ((index, function) in functions.withIndex()) {
            if (index in fixed || function.returnType != MirType.REF) continue
            contentOf(index, function)?.let { result[index] = ResultPlan(it, nodes.place()) }
        }
        return result
    }

    private fun contentOf(index: Int, function: MirFunction): FlatContent? {
        var result: FlatContent? = null
        for (instruction in 0..<function.heads.size) {
            if (function.op(instruction) != MirOp.RET) continue
            val content = contents.of(index, function.first[instruction]) ?: return null
            if (result != null && result !== content) return null
            result = content
        }
        return result?.takeIf { program.types.tuples.isReturnable(FlatLayouts.tuple(it.shape.all.map { slot -> slot.representation })) }
    }

    private companion object {
        val OPEN = FunctionFlag.EXPORTED.mask or FunctionFlag.CALLBACK.mask or FunctionFlag.FOREIGN.mask or FunctionFlag.CONTEXT.mask
    }
}
